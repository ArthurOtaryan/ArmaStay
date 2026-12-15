package com.armastay.pricing;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.GeoDistance;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.repository.RoomRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Price traffic light: is the price for these dates the usual one? Compares the average night price for the stay with
 * the listing's own base price (an accepted event price raises it) and with the median base price of similar approved
 * listings nearby. Deterministic, no LLM: the reasons are templates in en/ru/hy filled with numbers and event data.
 */
@Service
public class PriceFairnessService implements com.armastay.service.interfaces.IPriceFairnessService {

    public enum Color { GREEN, YELLOW, RED }

    public static final String EVENT_DEMAND = "EVENT_DEMAND";
    public static final String ABOVE_MARKET = "ABOVE_MARKET";
    public static final String BELOW_MARKET = "BELOW_MARKET";
    public static final int MAX_NIGHTS = 60;

    /** Median base price of similar listings; scope CITY or RADIUS (the city alone had too few). */
    public record Market(BigDecimal median, int comparables, String scope, double gap) {
    }

    public record Reason(String code, String text, Map<String, Object> details) {
    }

    public record CheaperDates(LocalDate checkIn, LocalDate checkOut, BigDecimal total, BigDecimal saving) {
    }

    public record CheaperListing(Long roomId, String name, String city, BigDecimal perNight, Double distanceKm) {
    }

    /**
     * color is null when there is not enough data to compare (then the traffic light is not shown and note says why).
     * eventUplift and deviation are shares (0.25 = 25%).
     */
    public record PriceFairness(Color color, boolean enoughData, BigDecimal quotedPerNight, BigDecimal total, BigDecimal basePrice,
                                double eventUplift, Market market, double deviation, List<Reason> reasons,
                                List<CheaperDates> cheaperDates, List<CheaperListing> cheaperListings, String note) {
    }

    /** Colour only, for search cards and chat results: no texts, no alternatives. deviationPct is null without data. */
    public record Light(Long roomId, Color color, boolean enoughData, Integer deviationPct, List<String> reasonCodes) {
    }

    /** The numbers behind both answers. */
    record Assessment(BigDecimal perNight, BigDecimal total, double eventUplift, Market market, double deviation,
                      boolean enoughData, Color color, List<String> reasonCodes, List<Room> pool, Optional<double[]> place) {
    }

    public static final int MAX_BATCH = 30;

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM");

    private final RoomRepository roomRepository;
    private final NightlyPriceResolver nightlyPriceResolver;
    private final DemandService demandService;
    private final CityGeoCatalog cityGeoCatalog;
    private final PriceFairnessProperties properties;
    private final Clock clock;

    public PriceFairnessService(RoomRepository roomRepository, NightlyPriceResolver nightlyPriceResolver, DemandService demandService,
                                CityGeoCatalog cityGeoCatalog, PriceFairnessProperties properties, Clock clock) {
        this.roomRepository = roomRepository;
        this.nightlyPriceResolver = nightlyPriceResolver;
        this.demandService = demandService;
        this.cityGeoCatalog = cityGeoCatalog;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Empty when the feature is off or the listing is missing or not approved.
     *
     * @throws IllegalArgumentException for dates that are not a future stay of 1..60 nights
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<PriceFairness> evaluate(Long roomId, LocalDate checkIn, LocalDate checkOut, Integer adults, String lang) {
        requireStay(checkIn, checkOut);
        if (!properties.isEnabled()) {
            return Optional.empty();
        }
        Optional<Room> room = roomRepository.findById(roomId)
                .filter(found -> found.getModerationStatus() == RoomModerationStatus.APPROVED
                        && found.getRoomPrice() != null && found.getRoomPrice().signum() > 0);
        if (room.isEmpty()) {
            return Optional.empty();
        }
        List<Room> approved = roomRepository.findByModerationStatus(RoomModerationStatus.APPROVED, Sort.by("id"));
        Set<Long> available = roomRepository.findAvailableRoomsByDates(checkIn, checkOut, Instant.now(clock).minus(BookingStatus.PENDING_HOLD))
                .stream().map(Room::getId).collect(Collectors.toSet());
        return Optional.of(evaluate(room.get(), approved, available, checkIn, checkOut, adults == null ? 1 : Math.max(1, adults), lang));
    }

    /**
     * Colours for many listings with the same dates (search cards, chat results): the approved listings and the
     * accepted event prices are loaded once, whatever the number of ids. Missing or hidden listings are left out.
     *
     * @throws IllegalArgumentException for bad dates or more than {@link #MAX_BATCH} ids
     */
    @Override
    @Transactional(readOnly = true)
    public Map<Long, Light> batch(List<Long> roomIds, LocalDate checkIn, LocalDate checkOut, Integer adults) {
        requireStay(checkIn, checkOut);
        if (roomIds == null || roomIds.size() > MAX_BATCH) {
            throw new IllegalArgumentException("Give 1-" + MAX_BATCH + " room ids");
        }
        return lights(roomIds, checkIn, checkOut, adults);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> greenIds(java.util.Collection<Long> roomIds, LocalDate checkIn, LocalDate checkOut, Integer adults) {
        if (roomIds == null || roomIds.isEmpty()) {
            return Set.of();
        }
        if (checkIn != null || checkOut != null) {
            requireStay(checkIn, checkOut);
        }
        return lights(List.copyOf(roomIds), checkIn, checkOut, adults).values().stream()
                .filter(light -> light.enoughData() && light.color() == Color.GREEN)
                .map(Light::roomId)
                .collect(Collectors.toSet());
    }

    /** Without dates one night at the base price is judged, so only the comparison with similar listings counts. */
    private Map<Long, Light> lights(List<Long> roomIds, LocalDate checkIn, LocalDate checkOut, Integer adults) {
        Map<Long, Light> lights = new LinkedHashMap<>();
        if (!properties.isEnabled() || roomIds.isEmpty()) {
            return lights;
        }
        List<Room> approved = roomRepository.findByModerationStatus(RoomModerationStatus.APPROVED, Sort.by("id"));
        Map<Long, Room> byId = approved.stream().collect(Collectors.toMap(Room::getId, room -> room, (a, b) -> a));
        Map<Long, BigDecimal> bases = new LinkedHashMap<>();
        for (Long id : roomIds) {
            Room room = byId.get(id);
            if (room != null && room.getRoomPrice() != null && room.getRoomPrice().signum() > 0) {
                bases.put(id, room.getRoomPrice());
            }
        }
        Map<Long, List<NightlyPriceResolver.Night>> nights = checkIn == null ? basePriceNights(bases)
                : nightlyPriceResolver.nightsForRooms(bases, checkIn, checkOut);
        int guests = adults == null ? 1 : Math.max(1, adults);
        bases.keySet().forEach(id -> {
            Assessment assessment = assess(byId.get(id), approved, nights.get(id), guests);
            lights.put(id, new Light(id, assessment.color(), assessment.enoughData(),
                    assessment.enoughData() ? percent(assessment.deviation()) : null, assessment.reasonCodes()));
        });
        return lights;
    }

    /** The whole computation for one listing, given the approved listings and which of them are free on those dates. */
    PriceFairness evaluate(Room room, List<Room> approved, Set<Long> available, LocalDate checkIn, LocalDate checkOut, int adults, String lang) {
        Assessment assessment = assess(room, approved, nightlyPriceResolver.nights(room.getId(), room.getRoomPrice(), checkIn, checkOut), adults);
        DemandService.StayDemand demand = assessment.place()
                .map(point -> demandService.stayDemand(point[0], point[1], checkIn, checkOut))
                .orElse(new DemandService.StayDemand(DemandService.Level.NONE, 0, List.of(), List.of()));
        String language = language(lang);
        List<Reason> reasons = new ArrayList<>();
        for (String code : assessment.reasonCodes()) {
            reasons.add(EVENT_DEMAND.equals(code) ? eventReason(assessment.eventUplift(), demand, language)
                    : marketReason(code, assessment.market(), language));
        }
        return new PriceFairness(assessment.color(), assessment.enoughData(), assessment.perNight(), assessment.total(),
                room.getRoomPrice(), round4(assessment.eventUplift()), assessment.market(), round4(assessment.deviation()),
                List.copyOf(reasons), cheaperDates(room, demand, assessment.total()),
                cheaperListings(room, assessment.pool(), available, assessment.perNight(), checkIn, checkOut, assessment.place()),
                assessment.enoughData() ? null : notEnoughData(language));
    }

    /** Colour and reason codes from the night prices of the stay and the similar listings. */
    Assessment assess(Room room, List<Room> approved, List<NightlyPriceResolver.Night> nights, int adults) {
        BigDecimal total = sum(nights);
        BigDecimal perNight = total.divide(BigDecimal.valueOf(nights.size()), 2, RoundingMode.HALF_UP);
        double eventUplift = ratio(perNight, room.getRoomPrice()) - 1;
        Optional<double[]> place = coordinates(room);
        List<Room> pool = comparables(room, approved, adults, place);
        Market market = null;
        if (pool.size() >= properties.getMinMarket()) {
            BigDecimal median = median(pool.stream().map(Room::getRoomPrice).toList());
            String scope = pool.stream().allMatch(other -> sameCity(room, other)) ? "CITY" : "RADIUS";
            market = new Market(median, pool.size(), scope, round4(ratio(perNight, median) - 1));
        }
        double deviation = market == null ? eventUplift : Math.max(eventUplift, market.gap());
        boolean enoughData = market != null || eventUplift > 0.005;
        List<String> codes = new ArrayList<>();
        if (eventUplift > 0.005) {
            codes.add(EVENT_DEMAND);
        }
        if (market != null && market.gap() > properties.getYellow()) {
            codes.add(ABOVE_MARKET);
        } else if (market != null && market.gap() < -properties.getYellow()) {
            codes.add(BELOW_MARKET);
        }
        return new Assessment(perNight, total, eventUplift, market, deviation, enoughData,
                enoughData ? colorOf(deviation) : null, List.copyOf(codes), pool, place);
    }

    @Override
    public boolean isEnabled() {
        return properties.isEnabled();
    }

    Color colorOf(double deviation) {
        if (deviation <= properties.getYellow() + 1e-9) {
            return Color.GREEN;
        }
        return deviation <= properties.getRed() + 1e-9 ? Color.YELLOW : Color.RED;
    }

    /** Similar approved listings: same kind, room for the guests, same room type (hotels) or ±1 room (houses); city first, then the radius. */
    List<Room> comparables(Room room, List<Room> approved, int adults, Optional<double[]> place) {
        List<Room> similar = approved.stream()
                .filter(other -> other.getId() != null && !other.getId().equals(room.getId()))
                .filter(other -> other.getRoomPrice() != null && other.getRoomPrice().signum() > 0)
                .filter(other -> other.getPropertyKind() == room.getPropertyKind())
                .filter(other -> other.getMaxCapacity() >= adults)
                .filter(other -> room.getPropertyKind() == PropertyKind.HOTEL
                        ? equalsIgnoreCase(other.getRoomType(), room.getRoomType())
                        : Math.abs(other.getApartmentRooms() - room.getApartmentRooms()) <= 1)
                .toList();
        List<Room> inCity = similar.stream().filter(other -> sameCity(room, other)).toList();
        if (inCity.size() >= properties.getMinComparables() || place.isEmpty()) {
            return inCity;
        }
        return similar.stream()
                .filter(other -> sameCity(room, other) || coordinates(other)
                        .map(point -> GeoDistance.km(place.get()[0], place.get()[1], point[0], point[1]) <= properties.getRadiusKm())
                        .orElse(false))
                .toList();
    }

    static BigDecimal median(List<BigDecimal> prices) {
        List<BigDecimal> sorted = prices.stream().sorted().toList();
        int size = sorted.size();
        if (size % 2 == 1) {
            return sorted.get(size / 2).setScale(2, RoundingMode.HALF_UP);
        }
        return sorted.get(size / 2 - 1).add(sorted.get(size / 2)).divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }

    private List<CheaperDates> cheaperDates(Room room, DemandService.StayDemand demand, BigDecimal total) {
        List<CheaperDates> options = new ArrayList<>();
        for (DemandService.CalmerStay calmer : demand.calmerDates()) {
            BigDecimal shifted = sum(nightlyPriceResolver.nights(room.getId(), room.getRoomPrice(), calmer.checkIn(), calmer.checkOut()));
            BigDecimal saving = total.subtract(shifted);
            if (saving.signum() > 0) {
                options.add(new CheaperDates(calmer.checkIn(), calmer.checkOut(), shifted, saving));
            }
            if (options.size() >= properties.getMaxCheaperDates()) {
                break;
            }
        }
        return List.copyOf(options);
    }

    /** Free similar listings whose price for the same dates is lower, cheapest first. */
    private List<CheaperListing> cheaperListings(Room room, List<Room> pool, Set<Long> available, BigDecimal perNight,
                                                 LocalDate checkIn, LocalDate checkOut, Optional<double[]> place) {
        List<CheaperListing> options = new ArrayList<>();
        List<Room> candidates = pool.stream()
                .filter(other -> available.contains(other.getId()))
                .filter(other -> other.getRoomPrice().compareTo(perNight) < 0)
                .sorted(Comparator.comparing(Room::getRoomPrice))
                .toList();
        for (Room other : candidates) {
            List<NightlyPriceResolver.Night> nights = nightlyPriceResolver.nights(other.getId(), other.getRoomPrice(), checkIn, checkOut);
            BigDecimal price = sum(nights).divide(BigDecimal.valueOf(nights.size()), 2, RoundingMode.HALF_UP);
            if (price.compareTo(perNight) >= 0) {
                continue;
            }
            Double km = place.flatMap(from -> coordinates(other)
                    .map(to -> Math.round(GeoDistance.km(from[0], from[1], to[0], to[1]) * 10.0) / 10.0)).orElse(null);
            options.add(new CheaperListing(other.getId(), other.getHotelName(), other.getCity(), price, km));
            if (options.size() >= properties.getMaxCheaperListings()) {
                break;
            }
        }
        return List.copyOf(options);
    }

    private Reason eventReason(double uplift, DemandService.StayDemand demand, String lang) {
        int pct = percent(uplift);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("percent", pct);
        Optional<DemandService.DemandEvent> event = demand.nights().stream()
                .flatMap(night -> night.events().stream())
                .min(Comparator.comparingDouble(DemandService.DemandEvent::distanceKm));
        if (event.isEmpty()) {
            return new Reason(EVENT_DEMAND, switch (lang) {
                case "ru" -> "+" + pct + "% к обычной цене этого жилья: хозяин принял цену на время события.";
                case "hy" -> "+" + pct + "% այս կացարանի սովորական գնի նկատմամբ․ տանտերը ընդունել է միջոցառման գինը։";
                default -> "+" + pct + "% over this listing's usual price: the host accepted an event price for these dates.";
            }, details);
        }
        DemandService.DemandEvent found = event.get();
        details.put("eventId", found.id());
        details.put("title", found.title());
        details.put("startsOn", found.startsOn());
        details.put("endsOn", found.endsOn());
        details.put("distanceKm", found.distanceKm());
        details.put("sourceUrl", found.sourceUrl());
        details.put("demo", found.demo());
        String dates = found.endsOn() == null || found.endsOn().equals(found.startsOn())
                ? found.startsOn().format(DAY) : found.startsOn().format(DAY) + "–" + found.endsOn().format(DAY);
        String km = String.format(Locale.ROOT, "%.1f", found.distanceKm());
        String text = switch (lang) {
            case "ru" -> "+" + pct + "% к обычной цене: «" + found.title() + "», " + dates + ", " + km + " км отсюда.";
            case "hy" -> "+" + pct + "% սովորական գնի նկատմամբ․ «" + found.title() + "», " + dates + ", " + km + " կմ այստեղից։";
            default -> "+" + pct + "% over the usual price: \"" + found.title() + "\", " + dates + ", " + km + " km away.";
        };
        return new Reason(EVENT_DEMAND, text, details);
    }

    private Reason marketReason(String code, Market market, String lang) {
        int pct = Math.abs(percent(market.gap()));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("percent", pct);
        details.put("comparables", market.comparables());
        details.put("median", market.median());
        details.put("scope", market.scope());
        String where = switch (lang) {
            case "ru" -> "CITY".equals(market.scope()) ? "в этом городе" : "в радиусе " + Math.round(properties.getRadiusKm()) + " км";
            case "hy" -> "CITY".equals(market.scope()) ? "այս քաղաքում" : Math.round(properties.getRadiusKm()) + " կմ շառավղում";
            default -> "CITY".equals(market.scope()) ? "in this city" : "within " + Math.round(properties.getRadiusKm()) + " km";
        };
        boolean above = ABOVE_MARKET.equals(code);
        String text = switch (lang) {
            case "ru" -> (above ? "На " + pct + "% дороже" : "На " + pct + "% дешевле") + " похожих объявлений " + where
                    + " (сравнили с " + market.comparables() + ").";
            case "hy" -> (above ? pct + "%-ով թանկ է" : pct + "%-ով էժան է") + " նմանատիպ հայտարարություններից " + where
                    + " (համեմատվել է " + market.comparables() + "-ի հետ)։";
            default -> pct + "% " + (above ? "more" : "less") + " than similar listings " + where + " (compared with " + market.comparables() + ").";
        };
        return new Reason(code, text, details);
    }

    private static String notEnoughData(String lang) {
        return switch (lang) {
            case "ru" -> "Недостаточно похожих объявлений для сравнения.";
            case "hy" -> "Համեմատության համար բավարար նմանատիպ հայտարարություններ չկան։";
            default -> "Not enough similar listings to compare.";
        };
    }

    private Optional<double[]> coordinates(Room room) {
        if (room.getLatitude() != null && room.getLongitude() != null) {
            return Optional.of(new double[]{room.getLatitude(), room.getLongitude()});
        }
        return room.getCity() == null ? Optional.empty()
                : cityGeoCatalog.findCenter(room.getCity()).map(center -> new double[]{center.latitude(), center.longitude()});
    }

    private static boolean sameCity(Room a, Room b) {
        return a.getCity() != null && b.getCity() != null && a.getCity().trim().equalsIgnoreCase(b.getCity().trim());
    }

    private static boolean equalsIgnoreCase(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    private Map<Long, List<NightlyPriceResolver.Night>> basePriceNights(Map<Long, BigDecimal> bases) {
        LocalDate today = LocalDate.now(clock);
        Map<Long, List<NightlyPriceResolver.Night>> nights = new LinkedHashMap<>();
        bases.forEach((id, price) -> nights.put(id, List.of(new NightlyPriceResolver.Night(today, price, false))));
        return nights;
    }

    private void requireStay(LocalDate checkIn, LocalDate checkOut) {
        LocalDate today = LocalDate.now(clock);
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn) || checkIn.isBefore(today)
                || ChronoUnit.DAYS.between(checkIn, checkOut) > MAX_NIGHTS) {
            throw new IllegalArgumentException("Give checkIn and checkOut: future dates, checkOut after checkIn, at most " + MAX_NIGHTS + " nights");
        }
    }

    private static BigDecimal sum(List<NightlyPriceResolver.Night> nights) {
        return nights.stream().map(NightlyPriceResolver.Night::price).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static double ratio(BigDecimal value, BigDecimal of) {
        return value.divide(of, 6, RoundingMode.HALF_UP).doubleValue();
    }

    private static int percent(double share) {
        return (int) Math.round(share * 100);
    }

    private static double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private static String language(String lang) {
        String value = lang == null ? "en" : lang.trim().toLowerCase(Locale.ROOT);
        return "ru".equals(value) || "hy".equals(value) ? value : "en";
    }
}
