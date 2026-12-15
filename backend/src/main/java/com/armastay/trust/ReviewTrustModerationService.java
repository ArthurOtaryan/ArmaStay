package com.armastay.trust;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.ListingReviewBurst;
import com.armastay.entity.MentionStance;
import com.armastay.entity.Review;
import com.armastay.entity.ReviewAspectMention;
import com.armastay.entity.ReviewDispute;
import com.armastay.entity.ReviewTrust;
import com.armastay.entity.ReviewTrustDecision;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.honesty.HonestyAspect;
import com.armastay.honesty.HonestyReportService;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ListingReviewBurstRepository;
import com.armastay.repository.ReviewAspectMentionRepository;
import com.armastay.repository.ReviewDisputeRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.ReviewTrustDecisionRepository;
import com.armastay.repository.ReviewTrustRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.interfaces.IReviewTrustService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Human side of review trust (TRU-4). The host can dispute a review behind a flag and sees the answer, but never whose
 * review weighs less or why. The admin sees stays, payment, groups and flags — not the hashes — and decides whether
 * the review counts in the honesty check; the review itself always stays on the page.
 */
@Service
public class ReviewTrustModerationService implements IReviewTrustService {

    private static final int MAX_TEXT = 500;
    private static final int DISPUTE_PERIOD_DAYS = 30;

    private final RoomRepository roomRepository;
    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final ReviewAspectMentionRepository mentionRepository;
    private final ReviewDisputeRepository disputeRepository;
    private final ReviewTrustRepository trustRepository;
    private final ReviewTrustDecisionRepository decisionRepository;
    private final ListingReviewBurstRepository burstRepository;
    private final HonestyReportService honestyReportService;
    private final TrustProperties properties;
    private final Clock clock;

    public ReviewTrustModerationService(RoomRepository roomRepository, ReviewRepository reviewRepository,
                                        BookingRepository bookingRepository, ReviewAspectMentionRepository mentionRepository,
                                        ReviewDisputeRepository disputeRepository, ReviewTrustRepository trustRepository,
                                        ReviewTrustDecisionRepository decisionRepository,
                                        ListingReviewBurstRepository burstRepository, HonestyReportService honestyReportService,
                                        TrustProperties properties, Clock clock) {
        this.roomRepository = roomRepository;
        this.reviewRepository = reviewRepository;
        this.bookingRepository = bookingRepository;
        this.mentionRepository = mentionRepository;
        this.disputeRepository = disputeRepository;
        this.trustRepository = trustRepository;
        this.decisionRepository = decisionRepository;
        this.burstRepository = burstRepository;
        this.honestyReportService = honestyReportService;
        this.properties = properties;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- host

    @Override
    public Response hostView(User landlord, Long roomId, String lang) {
        if (!properties.isEnabled() || ownRoom(landlord, roomId).isEmpty()) {
            return reply(404, "Room Not Found", null);
        }
        Map<Long, ReviewDispute> disputes = disputeRepository.findByRoomId(roomId).stream()
                .collect(Collectors.toMap(ReviewDispute::getReviewId, Function.identity()));
        Map<Long, List<ReviewAspectMention>> behindFlags = behindFlags(roomId);
        Map<String, Object> view = new LinkedHashMap<>();
        Optional<ListingReviewBurst> burst = burstRepository.findById(roomId).filter(ListingReviewBurst::isOpen);
        view.put("burst", burst.map(item -> Map.<String, Object>of("detectedAt", item.getDetectedAt().toString())).orElse(null));
        view.put("heldFlags", burst.isEmpty() ? List.of() : labels(honestyReportService.heldFlags(roomId), lang));
        view.put("disputesLeft", disputesLeft(roomId));
        Set<Long> ids = new LinkedHashSet<>(behindFlags.keySet());
        ids.addAll(disputes.keySet());
        view.put("reviews", reviewRepository.findAllById(ids).stream()
                .sorted(Comparator.comparing(Review::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(review -> hostRow(review, behindFlags.getOrDefault(review.getId(), List.of()), disputes.get(review.getId()), lang))
                .toList());
        return reply(200, "successful", view);
    }

    /** The same for every review behind a flag, whatever its weight: the list must not give away what was lowered. */
    private static Map<String, Object> hostRow(Review review, List<ReviewAspectMention> mentions, ReviewDispute dispute, String lang) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("reviewId", review.getId());
        row.put("rating", review.getRating());
        row.put("date", review.getCreatedAt() == null ? null : review.getCreatedAt().toLocalDate().toString());
        row.put("aspects", mentions.stream().map(mention -> mention.getAspect().label(lang)).distinct().toList());
        row.put("quotes", mentions.stream().map(ReviewAspectMention::getQuote).distinct().toList());
        row.put("dispute", dispute == null ? null : dispute.getStatus());
        row.put("disputeReason", dispute == null ? null : dispute.getReason());
        return row;
    }

    @Override
    public Response dispute(User landlord, Long roomId, Long reviewId, String text) {
        if (!properties.isEnabled() || ownRoom(landlord, roomId).isEmpty()) {
            return reply(404, "Room Not Found", null);
        }
        Optional<String> clean = clean(text);
        if (clean.isEmpty()) {
            return reply(400, "Explain in 1-" + MAX_TEXT + " characters why this review is not fair", null);
        }
        if (!behindFlags(roomId).containsKey(reviewId)) {
            boolean here = reviewRepository.findByIdWithDetails(reviewId)
                    .filter(review -> review.getRoom() != null && roomId.equals(review.getRoom().getId())).isPresent();
            return here ? reply(409, "Only a review that takes part in a flag can be disputed", null)
                    : reply(404, "Review not found", null);
        }
        if (disputeRepository.findByReviewId(reviewId).isPresent()) {
            return reply(409, "This review has already been disputed", null);
        }
        if (disputesLeft(roomId) <= 0) {
            return reply(429, "At most " + properties.getDisputesPerMonth() + " disputes per listing in 30 days", null);
        }
        ReviewDispute dispute = new ReviewDispute();
        dispute.setRoomId(roomId);
        dispute.setReviewId(reviewId);
        dispute.setHostId(landlord.getId());
        dispute.setText(clean.get());
        dispute.setCreatedAt(LocalDateTime.now(clock));
        try {
            disputeRepository.saveAndFlush(dispute);
        } catch (DataIntegrityViolationException exception) {
            return reply(409, "This review has already been disputed", null);
        }
        return hostView(landlord, roomId, "en");
    }

    private long disputesLeft(Long roomId) {
        return Math.max(0, properties.getDisputesPerMonth() - disputeRepository.countByRoomIdAndCreatedAtAfter(
                roomId, LocalDateTime.now(clock).minusDays(DISPUTE_PERIOD_DAYS)));
    }

    /** Review id → its contradicting mentions of the aspects that are flagged now or wait in a wave. */
    private Map<Long, List<ReviewAspectMention>> behindFlags(Long roomId) {
        Set<HonestyAspect> flagged = honestyReportService.flaggedAspects(roomId);
        return flagged.isEmpty() ? Map.of() : mentionRepository.findByRoomId(roomId).stream()
                .filter(mention -> mention.getStance() == MentionStance.CONTRADICTS && flagged.contains(mention.getAspect()))
                .collect(Collectors.groupingBy(ReviewAspectMention::getReviewId, LinkedHashMap::new, Collectors.toList()));
    }

    private Optional<Room> ownRoom(User landlord, Long roomId) {
        return roomRepository.findById(roomId).filter(room -> landlord != null && room.getOwner() != null
                && room.getOwner().getId().equals(landlord.getId()));
    }

    // ---------------------------------------------------------------- admin

    @Override
    public Response adminQueue(String lang) {
        List<ListingReviewBurst> bursts = burstRepository.findByStatusOrderByDetectedAtAsc(ListingReviewBurst.OPEN);
        List<ReviewDispute> disputes = disputeRepository.findByStatusOrderByCreatedAtAsc(ReviewDispute.OPEN);
        Map<Long, Set<HonestyAspect>> newcomers = honestyReportService.newcomerFlags();
        Set<Long> roomIds = new LinkedHashSet<>(newcomers.keySet());
        bursts.forEach(burst -> roomIds.add(burst.getRoomId()));
        disputes.forEach(dispute -> roomIds.add(dispute.getRoomId()));
        Map<Long, Room> rooms = roomRepository.findAllById(roomIds).stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        Map<Long, Map<String, Object>> summaries = summaries(
                reviewRepository.findWithAuthorsByIds(disputes.stream().map(ReviewDispute::getReviewId).toList()));
        Map<String, Object> queue = new LinkedHashMap<>();
        queue.put("bursts", bursts.stream().map(burst -> {
            Map<String, Object> row = listing(rooms.get(burst.getRoomId()), burst.getRoomId());
            row.put("detectedAt", burst.getDetectedAt().toString());
            row.put("windowStart", burst.getWindowStart().toString());
            row.put("negativeCount", burst.getNegativeCount());
            row.put("usualCount", burst.getUsualCount());
            row.put("heldFlags", labels(honestyReportService.heldFlags(burst.getRoomId()), lang));
            return row;
        }).toList());
        queue.put("newcomers", newcomers.entrySet().stream().map(entry -> {
            Map<String, Object> row = listing(rooms.get(entry.getKey()), entry.getKey());
            row.put("flags", labels(entry.getValue(), lang));
            return row;
        }).toList());
        queue.put("disputes", disputes.stream().map(dispute -> {
            Map<String, Object> row = listing(rooms.get(dispute.getRoomId()), dispute.getRoomId());
            row.put("disputeId", dispute.getId());
            row.put("text", dispute.getText());
            row.put("createdAt", dispute.getCreatedAt().toString());
            row.put("review", summaries.get(dispute.getReviewId()));
            return row;
        }).toList());
        return reply(200, "successful", queue);
    }

    @Override
    public Response adminRoom(Long roomId) {
        Optional<Room> room = roomRepository.findById(roomId);
        if (room.isEmpty()) {
            return reply(404, "Room Not Found", null);
        }
        Map<String, Object> view = listing(room.get(), roomId);
        view.put("burst", burstRepository.findById(roomId).map(burst -> Map.<String, Object>of(
                "status", burst.getStatus(), "detectedAt", burst.getDetectedAt().toString(),
                "negativeCount", burst.getNegativeCount(), "usualCount", burst.getUsualCount())).orElse(null));
        view.put("reviews", new ArrayList<>(summaries(reviewRepository.findWithAuthorsByRoomId(roomId)).values()));
        return reply(200, "successful", view);
    }

    /** Review, stay, payment, group and flags. Signals stay hashes in the database; here only their result is shown. */
    private Map<Long, Map<String, Object>> summaries(List<Review> reviews) {
        Map<Long, Map<String, Object>> result = new LinkedHashMap<>();
        if (reviews.isEmpty()) {
            return result;
        }
        List<Long> ids = reviews.stream().map(Review::getId).toList();
        Set<Long> roomIds = reviews.stream().map(review -> review.getRoom().getId()).collect(Collectors.toSet());
        Map<Long, ReviewTrust> trust = new LinkedHashMap<>();
        Map<String, Integer> groupSizes = new LinkedHashMap<>();
        trustRepository.findByRoomIds(roomIds).forEach(row -> {
            trust.put(row.getReviewId(), row);
            groupSizes.merge(String.valueOf(row.getClusterId()), 1, Integer::sum);
        });
        Map<Long, List<ReviewTrustDecision>> decisions = decisionRepository.findByReviewIdInOrderByIdAsc(ids).stream()
                .collect(Collectors.groupingBy(ReviewTrustDecision::getReviewId));
        Set<Long> authors = reviews.stream().filter(review -> review.getUser() != null)
                .map(review -> review.getUser().getId()).collect(Collectors.toSet());
        List<Booking> stays = authors.isEmpty() ? List.of() : bookingRepository.findByUser_IdInAndRoom_IdIn(authors, roomIds);
        for (Review review : reviews) {
            ReviewTrust row = trust.get(review.getId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("reviewId", review.getId());
            item.put("rating", review.getRating());
            item.put("comment", review.getComment());
            item.put("date", review.getCreatedAt() == null ? null : review.getCreatedAt().toLocalDate().toString());
            item.put("weight", row == null ? null : row.getWeight());
            item.put("flags", row == null ? List.of() : row.getFlags());
            item.put("clusterId", row == null ? null : row.getClusterId());
            item.put("clusterSize", row == null ? 1 : groupSizes.getOrDefault(String.valueOf(row.getClusterId()), 1));
            item.put("stays", stays(review, stays));
            item.put("decisions", decisions.getOrDefault(review.getId(), List.of()).stream().map(decision -> {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("counts", decision.isCounts());
                entry.put("reason", decision.getReason());
                entry.put("at", decision.getCreatedAt().toString());
                return entry;
            }).toList());
            result.put(review.getId(), item);
        }
        return result;
    }

    private static List<Map<String, Object>> stays(Review review, List<Booking> bookings) {
        return bookings.stream()
                .filter(booking -> review.getUser() != null && booking.getUser() != null
                        && booking.getUser().getId().equals(review.getUser().getId())
                        && booking.getRoom().getId().equals(review.getRoom().getId())
                        && booking.getStatus() == BookingStatus.CONFIRMED)
                .map(booking -> {
                    Map<String, Object> stay = new LinkedHashMap<>();
                    stay.put("checkIn", String.valueOf(booking.getCheckInDate()));
                    stay.put("checkOut", String.valueOf(booking.getCheckOutDate()));
                    stay.put("paidOnline", booking.getPaymentIntentId() != null && !booking.getPaymentIntentId().isBlank());
                    return stay;
                }).toList();
    }

    @Override
    public Response decide(User admin, Long reviewId, Boolean counts, String reason) {
        Optional<String> clean = clean(reason);
        if (counts == null || clean.isEmpty()) {
            return reply(400, "Say whether the review counts and give a reason (1-" + MAX_TEXT + " characters)", null);
        }
        Optional<Review> review = reviewRepository.findByIdWithDetails(reviewId);
        if (review.isEmpty() || review.get().getRoom() == null) {
            return reply(404, "Review not found", null);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        ReviewTrustDecision decision = new ReviewTrustDecision();
        decision.setReviewId(reviewId);
        decision.setCounts(counts);
        decision.setReason(clean.get());
        decision.setAdminId(admin == null ? null : admin.getId());
        decision.setCreatedAt(now);
        decisionRepository.save(decision);
        disputeRepository.findByReviewId(reviewId).ifPresent(dispute -> {
            dispute.setStatus(counts ? ReviewDispute.COUNTED : ReviewDispute.EXCLUDED);
            dispute.setReason(clean.get());
            dispute.setDecidedAt(now);
            disputeRepository.save(dispute);
        });
        Long roomId = review.get().getRoom().getId();
        honestyReportService.reaggregate(roomId);
        return adminRoom(roomId);
    }

    @Override
    public Response closeBurst(User admin, Long roomId, String note) {
        Optional<ListingReviewBurst> burst = burstRepository.findById(roomId).filter(ListingReviewBurst::isOpen);
        if (burst.isEmpty()) {
            return reply(404, "This listing has no open wave of reviews", null);
        }
        burst.get().setStatus(ListingReviewBurst.CLOSED);
        burst.get().setClosedAt(LocalDateTime.now(clock));
        burst.get().setClosedBy(admin == null ? null : admin.getId());
        burst.get().setNote(clean(note).orElse(null));
        burstRepository.save(burst.get());
        // Flags that waited now go the usual way: the host first, guests after the grace period.
        honestyReportService.reaggregate(roomId);
        return adminRoom(roomId);
    }

    // ---------------------------------------------------------------- helpers

    private static Map<String, Object> listing(Room room, Long roomId) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("roomId", roomId);
        row.put("hotelName", room == null ? null : room.getHotelName());
        row.put("city", room == null ? null : room.getCity());
        return row;
    }

    private static List<String> labels(Collection<HonestyAspect> aspects, String lang) {
        return aspects.stream().sorted().map(aspect -> aspect.label(lang)).toList();
    }

    private static Optional<String> clean(String text) {
        String trimmed = text == null ? "" : text.replaceAll("[\\p{Cntrl}&&[^\n]]", "").replaceAll("\\s+", " ").trim();
        return trimmed.isEmpty() || trimmed.length() > MAX_TEXT ? Optional.empty() : Optional.of(trimmed);
    }

    private static Response reply(int status, String message, Object data) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        response.setData(data);
        return response;
    }
}
