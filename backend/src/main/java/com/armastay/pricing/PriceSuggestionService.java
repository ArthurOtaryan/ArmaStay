package com.armastay.pricing;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.dto.PriceSuggestionDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.entity.PriceAdjustment;
import com.armastay.entity.PriceAdjustmentStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.EventRepository;
import com.armastay.repository.PriceAdjustmentRepository;
import com.armastay.repository.RoomRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Creates SUGGESTED price adjustments for the next {@link #HORIZON_DAYS} days and lets the host accept or
 * reject them. The reason text is a template, never model output. Accepted and rejected nights are never
 * overwritten; suggestions for past nights become EXPIRED.
 */
@Service
public class PriceSuggestionService {

    public static final int HORIZON_DAYS = 90;
    private static final Logger log = LoggerFactory.getLogger(PriceSuggestionService.class);

    private final PriceAdjustmentRepository adjustmentRepository;
    private final RoomRepository roomRepository;
    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final EventDemandPricing pricing;
    private final CityGeoCatalog cityGeoCatalog;
    private final Clock clock;

    public PriceSuggestionService(PriceAdjustmentRepository adjustmentRepository, RoomRepository roomRepository,
                                  BookingRepository bookingRepository, EventRepository eventRepository,
                                  EventDemandPricing pricing, CityGeoCatalog cityGeoCatalog, Clock clock) {
        this.adjustmentRepository = adjustmentRepository;
        this.roomRepository = roomRepository;
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.pricing = pricing;
        this.cityGeoCatalog = cityGeoCatalog;
        this.clock = clock;
    }

    /** Recomputes suggestions for every approved listing; returns counters. */
    @Transactional
    public Map<String, Object> run() {
        return compute(room -> true, adjustmentRepository.expireBefore(LocalDate.now(clock)));
    }

    /** The same for these listings only; nothing of any other listing is read for writing (demo reset). */
    @Transactional
    public Map<String, Object> runFor(java.util.Collection<Long> roomIds) {
        Set<Long> only = Set.copyOf(roomIds);
        return compute(room -> only.contains(room.getId()), 0);
    }

    private Map<String, Object> compute(java.util.function.Predicate<Room> included, int expired) {
        LocalDate today = LocalDate.now(clock);
        LocalDate end = today.plusDays(HORIZON_DAYS);
        List<Event> events = eventRepository.findActiveFrom(today);
        int created = 0;
        int updated = 0;
        int removed = 0;
        Map<String, Map<LocalDate, Double>> freeShareByGroup = new HashMap<>();
        for (Room room : roomRepository.findByModerationStatus(RoomModerationStatus.APPROVED, Sort.by("id"))) {
            if (!included.test(room)) {
                continue;
            }
            Optional<double[]> place = coordinates(room);
            if (place.isEmpty() || room.getRoomPrice() == null || room.getRoomPrice().signum() <= 0) {
                continue;
            }
            Map<LocalDate, Double> freeShare = freeShareByGroup.computeIfAbsent(
                    room.getCity() + "|" + room.getPropertyKind(), key -> freeShares(room.getCity(), room.getPropertyKind(), today, end));
            Map<LocalDate, PriceAdjustment> existing = adjustmentRepository
                    .findByRoomIdAndStayDateGreaterThanEqualOrderByStayDateAsc(room.getId(), today).stream()
                    .collect(Collectors.toMap(PriceAdjustment::getStayDate, Function.identity()));
            for (LocalDate night = today; night.isBefore(end); night = night.plusDays(1)) {
                PriceAdjustment current = existing.get(night);
                if (current != null && current.getStatus() != PriceAdjustmentStatus.SUGGESTED) {
                    continue;
                }
                EventDemandPricing.NightSuggestion suggestion = pricing.forNight(
                        events, place.get()[0], place.get()[1], night, freeShare.getOrDefault(night, 1.0));
                if (!suggestion.raisesPrice()) {
                    if (current != null) {
                        adjustmentRepository.delete(current);
                        removed++;
                    }
                    continue;
                }
                PriceAdjustment adjustment = current != null ? current : new PriceAdjustment();
                adjustment.setRoomId(room.getId());
                adjustment.setStayDate(night);
                adjustment.setBasePrice(room.getRoomPrice());
                adjustment.setMultiplier(suggestion.multiplier());
                adjustment.setSuggestedPrice(EventDemandPricing.price(room.getRoomPrice(), suggestion.multiplier()));
                adjustment.setEventId(suggestion.mainEvent().getId());
                adjustment.setEventKm(Math.round(suggestion.mainEventKm() * 10.0) / 10.0);
                adjustment.setReasonText(reason(QueryLanguage.EN, adjustment, suggestion.mainEvent()));
                adjustment.setStatus(PriceAdjustmentStatus.SUGGESTED);
                adjustmentRepository.save(adjustment);
                if (current == null) {
                    created++;
                } else {
                    updated++;
                }
            }
        }
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("created", created);
        totals.put("updated", updated);
        totals.put("removed", removed);
        totals.put("expired", expired);
        log.info("Price suggestions: {}", totals);
        return totals;
    }

    @Transactional(readOnly = true)
    public Response list(User landlord, Long roomId, String lang) {
        Optional<Response> denied = ownership(landlord, roomId);
        if (denied.isPresent()) {
            return denied.get();
        }
        LocalDate today = LocalDate.now(clock);
        List<PriceAdjustment> adjustments = adjustmentRepository.findByRoomIdAndStayDateGreaterThanEqualOrderByStayDateAsc(roomId, today);
        Set<Long> eventIds = adjustments.stream().map(PriceAdjustment::getEventId).filter(id -> id != null).collect(Collectors.toSet());
        Map<Long, Event> events = eventRepository.findAllById(eventIds).stream().collect(Collectors.toMap(Event::getId, Function.identity()));
        QueryLanguage language = language(lang);
        Response response = ok();
        response.setData(adjustments.stream().map(adjustment -> toDto(adjustment, events.get(adjustment.getEventId()), language)).toList());
        return response;
    }

    @Transactional
    public Response decide(User landlord, Long roomId, Long adjustmentId, boolean accept) {
        Optional<Response> denied = ownership(landlord, roomId);
        if (denied.isPresent()) {
            return denied.get();
        }
        Optional<PriceAdjustment> adjustment = adjustmentRepository.findById(adjustmentId)
                .filter(found -> found.getRoomId().equals(roomId));
        if (adjustment.isEmpty()) {
            return error(404, "Suggestion not found");
        }
        if (adjustment.get().getStayDate().isBefore(LocalDate.now(clock))
                || adjustment.get().getStatus() == PriceAdjustmentStatus.EXPIRED) {
            return error(409, "This night is over");
        }
        setDecision(adjustment.get(), accept);
        return ok();
    }

    @Transactional
    public Response acceptAll(User landlord, Long roomId) {
        Optional<Response> denied = ownership(landlord, roomId);
        if (denied.isPresent()) {
            return denied.get();
        }
        int accepted = 0;
        for (PriceAdjustment adjustment : adjustmentRepository
                .findByRoomIdAndStayDateGreaterThanEqualOrderByStayDateAsc(roomId, LocalDate.now(clock))) {
            if (adjustment.getStatus() == PriceAdjustmentStatus.SUGGESTED) {
                setDecision(adjustment, true);
                accepted++;
            }
        }
        Response response = ok();
        response.setData(Map.of("accepted", accepted));
        return response;
    }

    private void setDecision(PriceAdjustment adjustment, boolean accept) {
        adjustment.setStatus(accept ? PriceAdjustmentStatus.ACCEPTED : PriceAdjustmentStatus.REJECTED);
        adjustment.setDecidedAt(LocalDateTime.now(clock));
        adjustmentRepository.save(adjustment);
    }

    /** Share of listings of this kind in this city with no stay on each night (1.0 = all free). */
    Map<LocalDate, Double> freeShares(String city, PropertyKind kind, LocalDate from, LocalDate to) {
        long total = roomRepository.countByCityAndPropertyKindAndModerationStatus(city, kind, RoomModerationStatus.APPROVED);
        Map<LocalDate, Set<Long>> busy = new HashMap<>();
        for (Object[] stay : bookingRepository.findStaysInCity(city, kind, from, to)) {
            Long roomId = (Long) stay[0];
            for (LocalDate night = (LocalDate) stay[1]; night.isBefore((LocalDate) stay[2]); night = night.plusDays(1)) {
                busy.computeIfAbsent(night, key -> new HashSet<>()).add(roomId);
            }
        }
        Map<LocalDate, Double> shares = new HashMap<>();
        for (LocalDate night = from; night.isBefore(to); night = night.plusDays(1)) {
            int taken = busy.getOrDefault(night, Set.of()).size();
            shares.put(night, total <= 0 ? 1.0 : Math.max(0, 1 - (double) taken / total));
        }
        return shares;
    }

    static String reason(QueryLanguage language, PriceAdjustment adjustment, Event event) {
        int percent = percent(adjustment.getMultiplier());
        String km = adjustment.getEventKm() == null ? "?" : String.format(Locale.US, "%.1f", adjustment.getEventKm());
        String title = event == null ? "—" : event.getTitle();
        String date = event == null ? "" : ", " + event.getStartsOn();
        String source = event == null || event.getSourceUrl() == null ? "" : event.getSourceUrl();
        return switch (language) {
            case RU -> "+" + percent + "%: " + title + date + ", " + km + " км от объекта." + (source.isEmpty() ? "" : " Источник: " + source);
            case HY -> "+" + percent + "%՝ " + title + date + ", օբյեկտից " + km + " կմ։" + (source.isEmpty() ? "" : " Աղբյուր՝ " + source);
            case EN -> "+" + percent + "%: " + title + date + ", " + km + " km from the listing." + (source.isEmpty() ? "" : " Source: " + source);
        };
    }

    static int percent(BigDecimal multiplier) {
        return multiplier.subtract(BigDecimal.ONE).movePointRight(2).intValue();
    }

    private PriceSuggestionDTO toDto(PriceAdjustment adjustment, Event event, QueryLanguage language) {
        PriceSuggestionDTO dto = new PriceSuggestionDTO();
        dto.setId(adjustment.getId());
        dto.setRoomId(adjustment.getRoomId());
        dto.setStayDate(adjustment.getStayDate());
        dto.setBasePrice(adjustment.getBasePrice());
        dto.setMultiplier(adjustment.getMultiplier());
        dto.setPercent(percent(adjustment.getMultiplier()));
        dto.setSuggestedPrice(adjustment.getSuggestedPrice());
        dto.setReasonText(reason(language, adjustment, event));
        dto.setEventId(adjustment.getEventId());
        dto.setEventKm(adjustment.getEventKm());
        if (event != null) {
            dto.setEventTitle(event.getTitle());
            dto.setEventStartsOn(event.getStartsOn());
            dto.setSourceUrl(event.getSourceUrl());
            dto.setDemoEvent(event.isDemo());
        }
        dto.setStatus(adjustment.getStatus().name());
        return dto;
    }

    private Optional<double[]> coordinates(Room room) {
        if (room.getLatitude() != null && room.getLongitude() != null) {
            return Optional.of(new double[]{room.getLatitude(), room.getLongitude()});
        }
        return cityGeoCatalog.findCenter(room.getCity()).map(center -> new double[]{center.latitude(), center.longitude()});
    }

    private Optional<Response> ownership(User landlord, Long roomId) {
        Optional<Room> room = roomRepository.findById(roomId);
        if (room.isEmpty()) {
            return Optional.of(error(404, "Room Not Found"));
        }
        if (landlord == null || room.get().getOwner() == null || !room.get().getOwner().getId().equals(landlord.getId())) {
            return Optional.of(error(403, "This listing is not yours"));
        }
        return Optional.empty();
    }

    private static QueryLanguage language(String lang) {
        if (lang == null) {
            return QueryLanguage.EN;
        }
        return switch (lang.trim().toLowerCase(Locale.ROOT)) {
            case "ru" -> QueryLanguage.RU;
            case "hy" -> QueryLanguage.HY;
            default -> QueryLanguage.EN;
        };
    }

    private static Response ok() {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        return response;
    }

    private static Response error(int status, String message) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        return response;
    }
}
