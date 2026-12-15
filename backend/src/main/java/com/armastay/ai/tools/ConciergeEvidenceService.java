package com.armastay.ai.tools;

import com.armastay.amenities.AmenityCatalog;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.ListingHonestyAspect;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import com.armastay.pricing.PriceFairnessService;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.interfaces.IPriceFairnessService;
import com.armastay.service.interfaces.IRoomService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Evidence behind a search answer (CON-3), all of it read from stored data: which guests confirmed what, what they
 * disproved, what was left out because of it, and which single condition leaves nothing. The answer text is built from
 * these numbers by {@link ConciergeChatText}; the model never writes them. A failure here never breaks the search.
 */
@Component
public class ConciergeEvidenceService {

    private static final Logger log = LoggerFactory.getLogger(ConciergeEvidenceService.class);
    /** Cheaper dates need a full price check per listing, so only the cards shown first get them. */
    static final int CHEAPER_DATES_FOR = 3;
    private static final int REFUTED_LOOKUP = 50;
    private static final int REFUTED_SHOWN = 2;

    /** "confirmed" of "total" guests who wrote about the aspect. */
    public record Proof(HonestyAspect aspect, int confirmed, int total) {
    }

    /** "contradicting" of "total" guests disagree with what the host promised. */
    public record Flag(HonestyAspect aspect, int contradicting, int total) {
    }

    public record Cheaper(java.time.LocalDate checkIn, java.time.LocalDate checkOut, java.math.BigDecimal saving) {
    }

    /**
     * @param venueKm    distance to the event's venue; null when the search is not around an event
     * @param proofs     one per requested aspect
     * @param usualPrice the listing passed the fair price filter (also true for a search without dates)
     * @param protection event protection is on
     * @param cheaper    the same number of nights on calmer dates, when the listing is free then
     */
    public record Evidence(Double venueKm, List<Proof> proofs, boolean usualPrice, boolean protection, Cheaper cheaper) {
    }

    /** A listing that fits everything else but whose promise guests disproved. */
    public record Refuted(Long roomId, String name, String pagePath, HonestyAspect aspect, int contradicting, int total) {
    }

    /** Without this one condition there are {@code count} options. field/value as in the search arguments. */
    public record Relaxation(String field, String value, long count) {
    }

    private final ListingHonestyAspectRepository aspectRepository;
    private final RoomRepository roomRepository;
    private final IRoomService roomService;
    private final IPriceFairnessService priceFairnessService;
    private final boolean enabled;

    public ConciergeEvidenceService(ListingHonestyAspectRepository aspectRepository, RoomRepository roomRepository,
                                    IRoomService roomService, IPriceFairnessService priceFairnessService,
                                    @Value("${concierge.enabled:true}") boolean enabled) {
        this.aspectRepository = aspectRepository;
        this.roomRepository = roomRepository;
        this.roomService = roomService;
        this.priceFairnessService = priceFairnessService;
        this.enabled = enabled;
    }

    /** True when the guest asked for something the platform checks, so every option has to be explained. */
    static boolean asksForProof(RoomSearchCriteria criteria) {
        return hasAspects(criteria) || criteria.isFairPriceOnly() || Boolean.TRUE.equals(criteria.getEventProtection());
    }

    private static boolean hasAspects(RoomSearchCriteria criteria) {
        return criteria.getConfirmedAspects() != null && !criteria.getConfirmedAspects().isEmpty();
    }

    /** Evidence and flags for the found cards and, when asked for, the listings left out as disproved. */
    public void decorate(List<AiRoomSummary> rooms, Map<String, Object> data, RoomSearchCriteria criteria) {
        if (!enabled) {
            return;
        }
        try {
            attach(rooms, criteria);
            List<Refuted> refuted = refuted(criteria);
            if (!refuted.isEmpty()) {
                data.put("excludedContradicted", refuted);
            }
        } catch (RuntimeException exception) {
            log.warn("No evidence for this search: {}", exception.getMessage());
        }
    }

    private void attach(List<AiRoomSummary> rooms, RoomSearchCriteria criteria) {
        List<Long> ids = rooms.stream().map(AiRoomSummary::getId).filter(Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, Map<HonestyAspect, ListingHonestyAspect>> published = published(ids);
        boolean nearEvent = criteria.getNearEventId() != null;
        boolean explain = nearEvent || asksForProof(criteria);
        boolean dated = criteria.getCheckInDate() != null && criteria.getCheckOutDate() != null;
        int index = 0;
        for (AiRoomSummary room : rooms) {
            Map<HonestyAspect, ListingHonestyAspect> rows = published.getOrDefault(room.getId(), Map.of());
            List<Flag> flags = rows.values().stream().filter(ListingHonestyAspect::isGuestFlag)
                    .sorted(Comparator.comparing(ListingHonestyAspect::getAspect))
                    .map(row -> new Flag(row.getAspect(), row.getContradicting(), row.getSupporting() + row.getContradicting()))
                    .toList();
            if (!flags.isEmpty()) {
                // A known contradiction is shown even when the guest did not ask about that aspect.
                room.setHonestyFlags(flags);
            }
            if (explain) {
                List<Proof> proofs = !hasAspects(criteria) ? List.of() : criteria.getConfirmedAspects().stream()
                        .map(rows::get).filter(Objects::nonNull)
                        .filter(row -> row.getStatus() == ClaimStatus.CONFIRMED)
                        .map(row -> new Proof(row.getAspect(), row.getSupporting(), row.getSupporting() + row.getContradicting()))
                        .toList();
                Cheaper cheaper = index < CHEAPER_DATES_FOR && dated && (nearEvent || criteria.isFairPriceOnly())
                        ? cheaper(room.getId(), criteria) : null;
                room.setEvidence(new Evidence(nearEvent ? room.getDistanceKm() : null, proofs, criteria.isFairPriceOnly(),
                        Boolean.TRUE.equals(room.getEventProtection()), cheaper));
            }
            index++;
        }
    }

    private Map<Long, Map<HonestyAspect, ListingHonestyAspect>> published(List<Long> ids) {
        return aspectRepository.findPublishedByRoomIds(ids).stream().collect(Collectors.groupingBy(
                ListingHonestyAspect::getRoomId,
                Collectors.toMap(ListingHonestyAspect::getAspect, row -> row, (a, b) -> a, LinkedHashMap::new)));
    }

    /** The first calmer dates that save money and on which this listing is free. */
    private Cheaper cheaper(Long roomId, RoomSearchCriteria criteria) {
        if (!priceFairnessService.isEnabled()) {
            return null;
        }
        try {
            List<PriceFairnessService.CheaperDates> options = priceFairnessService
                    .evaluate(roomId, criteria.getCheckInDate(), criteria.getCheckOutDate(), criteria.getMinMaxAdults(), "en")
                    .map(PriceFairnessService.PriceFairness::cheaperDates).orElse(List.of());
            for (PriceFairnessService.CheaperDates option : options) {
                boolean free = roomRepository.findAvailableRoomsByDates(option.checkIn(), option.checkOut(),
                                Instant.now().minus(BookingStatus.PENDING_HOLD)).stream()
                        .anyMatch(room -> roomId.equals(room.getId()));
                if (free) {
                    return new Cheaper(option.checkIn(), option.checkOut(), option.saving());
                }
            }
        } catch (RuntimeException exception) {
            log.debug("No cheaper dates for room {}: {}", roomId, exception.getMessage());
        }
        return null;
    }

    /** Aspects the guest relies on: asked to be confirmed, or promised by a requested amenity. */
    private static Set<HonestyAspect> requestedAspects(RoomSearchCriteria criteria) {
        Set<HonestyAspect> requested = new LinkedHashSet<>(hasAspects(criteria) ? criteria.getConfirmedAspects() : List.of());
        if (criteria.getAmenities() != null) {
            criteria.getAmenities().forEach(code -> AmenityCatalog.shared().find(code)
                    .map(AmenityCatalog.Amenity::aspect).ifPresent(requested::add));
        }
        return requested;
    }

    /** "Quiet" by its description, but guests say otherwise: named with the numbers instead of silently left out. */
    List<Refuted> refuted(RoomSearchCriteria criteria) {
        Set<HonestyAspect> requested = requestedAspects(criteria);
        if (requested.isEmpty() || !criteria.isExcludeContradicted()) {
            return List.of();
        }
        RoomSearchCriteria open = copy(criteria);
        open.setConfirmedAspects(null);
        open.setExcludeContradicted(false);
        open.setLimit(REFUTED_LOOKUP);
        open.setPage(0);
        List<RoomDTO> candidates = rooms(roomService.searchRooms(open));
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<Long, Map<HonestyAspect, ListingHonestyAspect>> published = published(candidates.stream().map(RoomDTO::getId).toList());
        List<Refuted> refuted = new ArrayList<>();
        for (RoomDTO room : candidates) {
            Optional<ListingHonestyAspect> row = published.getOrDefault(room.getId(), Map.of()).values().stream()
                    .filter(ListingHonestyAspect::isGuestFlag).filter(item -> requested.contains(item.getAspect())).findFirst();
            if (row.isPresent()) {
                refuted.add(new Refuted(room.getId(), room.getHotelName() == null ? room.getRoomType() : room.getHotelName(),
                        RoomChatLinkAppender.pagePath(room.getId()), row.get().getAspect(), row.get().getContradicting(),
                        row.get().getSupporting() + row.get().getContradicting()));
                if (refuted.size() == REFUTED_SHOWN) {
                    break;
                }
            }
        }
        return refuted;
    }

    /**
     * After an empty search with checked conditions: which single condition, dropped alone, gives options (the one that
     * gives the most). Empty when no single one helps or nothing was checked.
     */
    public Optional<Relaxation> relaxation(RoomSearchCriteria criteria) {
        if (!enabled || !asksForProof(criteria)) {
            return Optional.empty();
        }
        try {
            List<Relaxation> options = new ArrayList<>();
            if (hasAspects(criteria)) {
                for (HonestyAspect aspect : criteria.getConfirmedAspects()) {
                    List<HonestyAspect> rest = criteria.getConfirmedAspects().stream().filter(item -> item != aspect).toList();
                    without(options, criteria, "confirmedAspects", aspect.name(), copy -> copy.setConfirmedAspects(rest));
                }
            }
            if (criteria.isFairPriceOnly()) {
                without(options, criteria, "fairPriceOnly", null, copy -> copy.setFairPriceOnly(false));
            }
            if (Boolean.TRUE.equals(criteria.getEventProtection())) {
                without(options, criteria, "eventProtection", null, copy -> copy.setEventProtection(null));
            }
            if (criteria.getAmenities() != null) {
                for (String code : criteria.getAmenities()) {
                    List<String> rest = criteria.getAmenities().stream().filter(item -> !item.equals(code)).toList();
                    without(options, criteria, "amenities", code, copy -> copy.setAmenities(rest));
                }
            }
            if (criteria.getMaxRoomPrice() != null && criteria.getTotalBudget() == null) {
                without(options, criteria, "maxRoomPrice", criteria.getMaxRoomPrice().stripTrailingZeros().toPlainString(),
                        copy -> copy.setMaxRoomPrice(null));
            }
            // On equal counts the first one stays: the checks come before the ordinary filters.
            return options.stream().reduce((best, next) -> next.count() > best.count() ? next : best);
        } catch (RuntimeException exception) {
            log.warn("Could not find the blocking condition: {}", exception.getMessage());
            return Optional.empty();
        }
    }

    private void without(List<Relaxation> options, RoomSearchCriteria criteria, String field, String value,
                         Consumer<RoomSearchCriteria> change) {
        RoomSearchCriteria copy = copy(criteria);
        change.accept(copy);
        copy.setLimit(1);
        copy.setPage(0);
        Response response = roomService.searchRooms(copy);
        long count = response.getStatusCode() == 200 && response.getTotalCount() != null ? response.getTotalCount() : 0;
        if (count > 0) {
            options.add(new Relaxation(field, value, count));
        }
    }

    private static RoomSearchCriteria copy(RoomSearchCriteria criteria) {
        RoomSearchCriteria copy = new RoomSearchCriteria();
        BeanUtils.copyProperties(criteria, copy);
        return copy;
    }

    private static List<RoomDTO> rooms(Response response) {
        return response.getStatusCode() == 200 && response.getRoomList() != null ? response.getRoomList() : List.of();
    }
}
