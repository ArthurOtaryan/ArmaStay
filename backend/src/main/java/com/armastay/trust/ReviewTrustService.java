package com.armastay.trust;

import com.armastay.ai.support.GeoDistance;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingSignal;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.ListingReviewBurst;
import com.armastay.entity.Review;
import com.armastay.entity.ReviewTrust;
import com.armastay.entity.ReviewTrustDecision;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.BookingSignalRepository;
import com.armastay.repository.ListingReviewBurstRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.ReviewTrustDecisionRepository;
import com.armastay.repository.ReviewTrustRepository;
import com.armastay.repository.RoomRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Facts from the database → weight and cluster of every review of one listing (TRU-2, TRU-3), stored in review_trust.
 * A fixed number of queries for any number of reviews. Reviews themselves are never changed.
 */
@Service
public class ReviewTrustService {

    private static final Logger log = LoggerFactory.getLogger(ReviewTrustService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");

    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final BookingSignalRepository signalRepository;
    private final RoomRepository roomRepository;
    private final ReviewTrustRepository trustRepository;
    private final ReviewTrustDecisionRepository decisionRepository;
    private final ListingReviewBurstRepository burstRepository;
    private final ReviewBurstDetector burstDetector;
    private final ReviewTrustScorer scorer;
    private final ReviewClusterer clusterer;
    private final TrustProperties properties;
    private final Clock clock;

    public ReviewTrustService(ReviewRepository reviewRepository, BookingRepository bookingRepository,
                              BookingSignalRepository signalRepository, RoomRepository roomRepository,
                              ReviewTrustRepository trustRepository, ReviewTrustDecisionRepository decisionRepository,
                              ListingReviewBurstRepository burstRepository, ReviewBurstDetector burstDetector,
                              ReviewTrustScorer scorer, ReviewClusterer clusterer,
                              TrustProperties properties, Clock clock) {
        this.reviewRepository = reviewRepository;
        this.bookingRepository = bookingRepository;
        this.signalRepository = signalRepository;
        this.roomRepository = roomRepository;
        this.trustRepository = trustRepository;
        this.decisionRepository = decisionRepository;
        this.burstRepository = burstRepository;
        this.burstDetector = burstDetector;
        this.scorer = scorer;
        this.clusterer = clusterer;
        this.properties = properties;
        this.clock = clock;
    }

    /** Recomputes and stores; review id → trust. Empty when the layer is off (then every review counts fully and alone). */
    @Transactional
    public Map<Long, ReviewTrust> refresh(Long roomId) {
        if (!properties.isEnabled()) {
            return Map.of();
        }
        Room room = roomRepository.findById(roomId).orElse(null);
        List<Review> reviews = reviewRepository.findWithAuthorsByRoomId(roomId);
        if (room == null || reviews.isEmpty()) {
            return Map.of();
        }
        Set<Long> authorIds = reviews.stream().map(Review::getUser).filter(Objects::nonNull).map(User::getId)
                .collect(Collectors.toSet());
        Map<Long, List<Booking>> stays = authorIds.isEmpty() ? Map.of()
                : bookingRepository.findByUser_IdInAndStatus(authorIds, BookingStatus.CONFIRMED).stream()
                .collect(Collectors.groupingBy(booking -> booking.getUser().getId()));
        Map<Long, List<Integer>> ratings = authorIds.isEmpty() ? Map.of()
                : reviewRepository.findAuthorRatings(authorIds).stream().collect(Collectors.groupingBy(
                row -> (Long) row[0], Collectors.mapping(row -> (Integer) row[1], Collectors.toList())));
        Map<Long, List<Room>> owned = authorIds.isEmpty() ? Map.of()
                : roomRepository.findByOwnerIdIn(authorIds).stream()
                .collect(Collectors.groupingBy(listing -> listing.getOwner().getId()));

        Map<Long, Booking> reviewed = new HashMap<>();
        reviews.forEach(review -> {
            Booking stay = reviewedStay(review, roomId, stays);
            if (stay != null) {
                reviewed.put(review.getId(), stay);
            }
        });
        Map<Long, Long> clusters = clusters(reviews, reviewed);
        Map<Long, Set<Long>> authorsByCluster = new HashMap<>();
        reviews.forEach(review -> authorsByCluster.computeIfAbsent(clusters.get(review.getId()), key -> new HashSet<>())
                .add(review.getId()));

        Map<Long, ReviewTrustDecision> decisions = decisionRepository
                .findByReviewIdInOrderByIdAsc(reviews.stream().map(Review::getId).toList()).stream()
                .collect(Collectors.toMap(ReviewTrustDecision::getReviewId, Function.identity(), (older, newer) -> newer));
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<ListingReviewBurst> burst = openBurst(roomId, reviews, now);

        Map<Long, ReviewTrust> result = new HashMap<>();
        for (Review review : reviews) {
            Long authorId = review.getUser() == null ? null : review.getUser().getId();
            Booking stay = reviewed.get(review.getId());
            ReviewTrustScorer.Score score = scorer.score(new ReviewTrustScorer.Author(
                    isCompetitor(room, review, owned.getOrDefault(authorId, List.of())),
                    review.getUser() == null ? null : review.getUser().getCreatedAt(),
                    stay == null || stay.getCreatedAt() == null ? null : LocalDateTime.ofInstant(stay.getCreatedAt(), ZONE),
                    stay == null ? null : stays.get(authorId).stream().noneMatch(other -> !other.getId().equals(stay.getId())
                            && other.getCheckOutDate() != null && !other.getCheckOutDate().isAfter(stay.getCheckInDate())),
                    ratings.getOrDefault(authorId, List.of())));
            Set<TrustFlag> flags = EnumSet.noneOf(TrustFlag.class);
            flags.addAll(score.flags());
            Long cluster = clusters.get(review.getId());
            if (authorsByCluster.get(cluster).size() > 1) {
                flags.add(TrustFlag.LINKED_ACCOUNTS);
            }
            double weight = score.weight();
            double weightIfNotNew = score.weightIfNotNew();
            ReviewTrustDecision decision = decisions.get(review.getId());
            if (decision != null) {
                flags.add(decision.isCounts() ? TrustFlag.COUNTED_BY_ADMIN : TrustFlag.EXCLUDED_BY_ADMIN);
                weight = decision.isCounts() ? 1 : 0;
                weightIfNotNew = weight;
            } else if (burst.isPresent() && inBurst(review, burst.get())) {
                // Waits for the admin's check; a review the admin has already decided on does not.
                flags.add(TrustFlag.BURST);
            }
            ReviewTrust row = new ReviewTrust();
            row.setReviewId(review.getId());
            row.setClusterId(cluster);
            row.setWeight(BigDecimal.valueOf(weight).setScale(3, RoundingMode.HALF_UP));
            row.setWeightIfNotNew(BigDecimal.valueOf(weightIfNotNew).setScale(3, RoundingMode.HALF_UP));
            row.setFlags(flags.stream().map(Enum::name).toList());
            row.setComputedAt(now);
            result.put(review.getId(), row);
        }
        trustRepository.saveAll(result.values());
        return result;
    }

    /** The open wave of this listing: the stored one, or a new one just detected. */
    private Optional<ListingReviewBurst> openBurst(Long roomId, List<Review> reviews, LocalDateTime now) {
        Optional<ListingReviewBurst> stored = burstRepository.findById(roomId);
        if (stored.isPresent() && stored.get().isOpen()) {
            return stored;
        }
        return burstDetector.detect(reviews.stream()
                        .map(review -> new ReviewBurstDetector.Rated(review.getCreatedAt(), review.getRating())).toList(),
                now, stored.map(ListingReviewBurst::getClosedAt).orElse(null)).map(found -> {
            ListingReviewBurst burst = stored.orElseGet(ListingReviewBurst::new);
            burst.setRoomId(roomId);
            burst.setStatus(ListingReviewBurst.OPEN);
            burst.setWindowStart(found.windowStart());
            burst.setNegativeCount(found.negatives());
            burst.setUsualCount(BigDecimal.valueOf(found.usual()).setScale(2, RoundingMode.HALF_UP));
            burst.setDetectedAt(now);
            burst.setClosedAt(null);
            burst.setClosedBy(null);
            burst.setNote(null);
            log.info("Unusual wave of reviews: room {}, {} bad reviews", roomId, found.negatives());
            ListingReviewBurst saved = burstRepository.save(burst);
            notifyHost(roomId);
            return saved;
        });
    }

    /** Optional so hand-built tests work without e-mail. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.armastay.service.EmailService emailService;

    private void notifyHost(Long roomId) {
        if (emailService == null) {
            return;
        }
        try {
            roomRepository.findById(roomId).ifPresent(room -> {
                User owner = room.getOwner();
                if (owner != null && owner.getEmail() != null) {
                    String name = room.getHotelName() == null ? room.getRoomType() : room.getHotelName();
                    emailService.sendEventProtectionNotice(owner, "Проверяем необычную волну отзывов", List.of(
                            "На объект «" + name + "» за короткое время пришло необычно много негативных отзывов. Мы их проверяем.",
                            "До проверки новые предупреждения гостям не показываются. Сами отзывы остаются на странице.",
                            "Подробности — «Мои объявления → Проверка объявления»."));
                }
            });
        } catch (RuntimeException exception) {
            log.warn("Wave notice for room {} not sent: {}", roomId, exception.getMessage());
        }
    }

    private static boolean inBurst(Review review, ListingReviewBurst burst) {
        return review.getCreatedAt() != null && review.getCreatedAt().isAfter(burst.getWindowStart())
                && review.getRating() != null && review.getRating() <= ReviewBurstDetector.NEGATIVE;
    }

    /** The author's latest confirmed stay here that had ended when the review was written; null = unknown. */
    private static Booking reviewedStay(Review review, Long roomId, Map<Long, List<Booking>> stays) {
        if (review.getUser() == null) {
            return null;
        }
        LocalDate written = review.getCreatedAt() == null ? null : review.getCreatedAt().toLocalDate();
        return stays.getOrDefault(review.getUser().getId(), List.of()).stream()
                .filter(booking -> booking.getRoom() != null && roomId.equals(booking.getRoom().getId()))
                .filter(booking -> booking.getCheckInDate() != null && booking.getCheckOutDate() != null)
                .filter(booking -> written == null || !booking.getCheckOutDate().isAfter(written))
                .max(Comparator.comparing(Booking::getCheckOutDate).thenComparing(Booking::getId))
                .orElse(null);
    }

    private Map<Long, Long> clusters(List<Review> reviews, Map<Long, Booking> reviewed) {
        Set<Long> bookingIds = reviewed.values().stream().map(Booking::getId).collect(Collectors.toSet());
        Map<Long, BookingSignal> signals = bookingIds.isEmpty() ? Map.of()
                : signalRepository.findAllById(bookingIds).stream()
                .collect(Collectors.toMap(BookingSignal::getBookingId, Function.identity()));
        Set<String> devices = signals.values().stream().map(BookingSignal::getDeviceHash).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<String> common = devices.isEmpty() ? Set.of()
                : new HashSet<>(signalRepository.findDevicesOfMoreAccountsThan(devices, properties.getCommonDeviceAccounts()));
        List<ReviewClusterer.Stay> stays = new ArrayList<>();
        for (Review review : reviews) {
            Booking booking = reviewed.get(review.getId());
            BookingSignal signal = booking == null ? null : signals.get(booking.getId());
            stays.add(new ReviewClusterer.Stay(review.getId(),
                    signal == null ? null : signal.getCardFingerprint(),
                    signal == null ? null : signal.getDeviceHash(),
                    signal == null ? null : signal.getIpHash(),
                    booking == null ? null : booking.getCheckInDate(),
                    booking == null ? null : booking.getCheckOutDate()));
        }
        return clusterer.clusters(stays, common);
    }

    /** The author rents out the same kind of place within the radius, approved by the time of the review. */
    private boolean isCompetitor(Room room, Review review, List<Room> owned) {
        return owned.stream()
                .filter(other -> other.getPropertyKind() == room.getPropertyKind())
                .filter(other -> other.getApprovedAt() == null
                        ? other.getModerationStatus() == RoomModerationStatus.APPROVED
                        : review.getCreatedAt() == null || !other.getApprovedAt().isAfter(review.getCreatedAt()))
                .anyMatch(other -> near(room, other));
    }

    private boolean near(Room a, Room b) {
        if (a.getLatitude() != null && a.getLongitude() != null && b.getLatitude() != null && b.getLongitude() != null) {
            return GeoDistance.km(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude())
                    <= properties.getCompetitorRadiusKm();
        }
        return a.getCity() != null && a.getCity().equalsIgnoreCase(b.getCity());
    }
}
