package com.armastay.config.seed;

import com.armastay.amenities.AmenityService;
import com.armastay.entity.MentionStance;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Review;
import com.armastay.entity.ReviewAspectMention;
import com.armastay.entity.ReviewTaggingState;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.honesty.HonestyAspect;
import com.armastay.honesty.HonestyReportService;
import com.armastay.honesty.HonestyText;
import com.armastay.pricing.HouseStayRules;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.ReviewAspectMentionRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.ReviewTaggingStateRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dev demo for amenities (AMN-7), after the other demo seeders:
 * <ol>
 *   <li>every dev-catalog listing without amenities gets plausible ones ({@link DemoAmenityPlan}), approved as they are;</li>
 *   <li>one invented listing, "Demo: Sunny Top Floor near Cascade", ticks air conditioning while three guests write
 *       that it was not there or did not work — the honesty check flags HEATING_COOLING with no model call: the review
 *       tags are stored as a tagger would (exact quotes) and marked as tagged, and the report is aggregated.</li>
 * </ol>
 * Idempotent; off with amenities.demo.enabled=false.
 */
@Component
@Profile("dev")
@Order(150)
public class DemoAmenitySeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAmenitySeeder.class);
    static final String HEAT_DEMO = "Demo: Sunny Top Floor near Cascade";

    /** A review of the heat demo and the mention a tagger would store for it (exact substring of the text). */
    record HeatReview(int rating, String text, int daysAgo, HonestyAspect aspect, MentionStance stance, String quote) {
    }

    static final List<HeatReview> HEAT_REVIEWS = List.of(
            new HeatReview(2, "Кондиционера в спальне не было, ночью +31, спать невозможно. Хозяин сказал, что купит к следующему лету.",
                    20, HonestyAspect.HEATING_COOLING, MentionStance.CONTRADICTS, "Кондиционера в спальне не было"),
            new HeatReview(2, "Great view of Cascade, but the air conditioner never worked in July and the flat was boiling.",
                    35, HonestyAspect.HEATING_COOLING, MentionStance.CONTRADICTS, "the air conditioner never worked in July"),
            new HeatReview(3, "Տեղը լավն է, բայց շատ շոգ էր, օդորակիչը չէր աշխատում։",
                    50, HonestyAspect.HEATING_COOLING, MentionStance.CONTRADICTS, "օդորակիչը չէր աշխատում"),
            new HeatReview(4, "Location is perfect and the kitchen had everything we needed.",
                    70, HonestyAspect.KITCHEN_EQUIPMENT, MentionStance.SUPPORTS, "the kitchen had everything we needed")
    );

    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final ReviewAspectMentionRepository mentionRepository;
    private final ReviewTaggingStateRepository taggingStateRepository;
    private final ListingHonestyReportRepository reportRepository;
    private final AmenityService amenityService;
    private final HonestyReportService reportService;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final boolean enabled;

    public DemoAmenitySeeder(RoomRepository roomRepository, UserRepository userRepository, ReviewRepository reviewRepository,
                             ReviewAspectMentionRepository mentionRepository, ReviewTaggingStateRepository taggingStateRepository,
                             ListingHonestyReportRepository reportRepository, AmenityService amenityService,
                             HonestyReportService reportService, JdbcTemplate jdbcTemplate,
                             PlatformTransactionManager transactionManager, Clock clock,
                             @Value("${amenities.demo.enabled:true}") boolean enabled) {
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.reviewRepository = reviewRepository;
        this.mentionRepository = mentionRepository;
        this.taggingStateRepository = taggingStateRepository;
        this.reportRepository = reportRepository;
        this.amenityService = amenityService;
        this.reportService = reportService;
        this.jdbcTemplate = jdbcTemplate;
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        int filled = fillCatalog();
        if (filled > 0) {
            log.info("Demo amenities added to {} dev-catalog listings", filled);
        }
        userRepository.findByEmail(DevSeedPlan.HOST_EMAIL).ifPresentOrElse(this::heatDemo,
                () -> log.info("Amenity honesty demo skipped: seed host {} is missing.", DevSeedPlan.HOST_EMAIL));
    }

    /**
     * Listings without any amenity: the dev catalog and the route demo houses. Not the honesty demos ("Demo: …"),
     * whose promises and statuses are a fixed scenario (DemoHonestySeeder).
     */
    int fillCatalog() {
        Map<Long, List<com.armastay.dto.AmenityDTO>> current;
        List<Room> rooms = roomRepository.findAll().stream()
                .filter(room -> !room.isDemo() || room.getHotelName() == null || !room.getHotelName().startsWith("Demo:"))
                .filter(room -> !DemoEgyptSeeder.isDemoHotel(room)) // the Egypt scene shows no amenities
                .toList();
        current = amenityService.forRooms(rooms.stream().map(Room::getId).toList());
        int filled = 0;
        for (Room room : rooms) {
            if (!current.getOrDefault(room.getId(), List.of()).isEmpty()) {
                continue;
            }
            amenityService.replace(room.getId(), DemoAmenityPlan.amenitiesFor(room.getId(), room.getPropertyKind(),
                    room.getCity(), room.getMaxChildren()));
            if (room.getModerationStatus() == RoomModerationStatus.APPROVED) {
                amenityService.snapshotApproved(room.getId());
                if (reportRepository.existsById(room.getId())) {
                    // Stored tags only, no model call: ticked amenities join the existing promises.
                    reportService.reaggregate(room.getId());
                }
            }
            filled++;
        }
        return filled;
    }

    /** The flagged listing only; the catalog is left alone. */
    void restoreHeatDemo() {
        if (enabled) {
            userRepository.findByEmail(DevSeedPlan.HOST_EMAIL).ifPresent(this::heatDemo);
        }
    }

    private void heatDemo(User host) {
        Room room = roomRepository.findByDemoTrueOrderByIdAsc().stream()
                .filter(candidate -> HEAT_DEMO.equals(candidate.getHotelName())).findFirst()
                .orElseGet(() -> transactions.execute(status -> createHeatDemo(host)));
        if (room == null) {
            return;
        }
        if (!reportRepository.existsById(room.getId())) {
            reportService.reaggregate(room.getId());
            log.info("Amenity honesty demo ready: \"{}\" (room {}) — air conditioning ticked, guests say it was not there", HEAT_DEMO, room.getId());
        }
    }

    private Room createHeatDemo(User host) {
        List<User> guests = new java.util.ArrayList<>();
        for (int i = 9; i <= 12; i++) {
            userRepository.findByEmail("seed.user%02d@armastay.local".formatted(i)).ifPresent(guests::add);
        }
        if (guests.size() < HEAT_REVIEWS.size()) {
            log.info("Amenity honesty demo skipped: not enough seed guests");
            return null;
        }
        String photo = roomRepository.findAll().stream().map(Room::getRoomPhotoUrl)
                .filter(url -> url != null && !url.isBlank()).findFirst().orElse(null);
        Room room = roomRepository.save(heatRoom(host, photo));
        amenityService.replace(room.getId(), heatTicks());
        amenityService.snapshotApproved(room.getId());
        for (int i = 0; i < HEAT_REVIEWS.size(); i++) {
            addReview(room, guests.get(i), HEAT_REVIEWS.get(i));
        }
        roomRepository.refreshRatingStats(room.getId());
        return room;
    }

    DemoListingState state() {
        List<DemoListingState.ReviewState> reviews = new java.util.ArrayList<>();
        for (int i = 0; i < HEAT_REVIEWS.size(); i++) {
            HeatReview review = HEAT_REVIEWS.get(i);
            reviews.add(new DemoListingState.ReviewState(DemoListingState.guest(9 + i), review.text(), review.daysAgo(),
                    (room, guest) -> addReview(room, guest, review)));
        }
        return new DemoListingState(heatRoom(null, null), false, null, false, heatTicks(), reviews);
    }

    private static Room heatRoom(User host, String photo) {
        Room room = new Room();
        room.setHotelName(HEAT_DEMO);
        room.setCity("Yerevan");
        room.setAddress("Tamanyan Street, Yerevan (demo)");
        room.setLatitude(40.1912);
        room.setLongitude(44.5153);
        room.setRoomType("Apartment");
        room.setPropertyKind(PropertyKind.HOUSE);
        room.setApartmentRooms(2);
        room.setRoomPrice(BigDecimal.valueOf(58));
        room.setRoomDescription("Top-floor two-room apartment two minutes from the Cascade, with a balcony over the city.");
        room.setMaxAdults(3);
        room.setMaxChildren(1);
        room.setMaxCapacity(4);
        HouseStayRules.applyDefaults(room);
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        room.setPrimaryPhoto(photo, null);
        room.setOwner(host);
        room.setDemo(true);
        return room;
    }

    private static Map<String, String> heatTicks() {
        Map<String, String> ticks = new LinkedHashMap<>();
        ticks.put("WIFI", "50");
        ticks.put("AIR_CONDITIONING", "ALL_ROOMS");
        ticks.put("KITCHEN", null);
        ticks.put("WASHING_MACHINE", null);
        ticks.put("BALCONY", null);
        ticks.put("ELEVATOR", null);
        return ticks;
    }

    private void addReview(Room room, User guest, HeatReview spec) {
            Review review = new Review();
            review.setRating(spec.rating());
            review.setComment(spec.text());
            review.setUser(guest);
            review.setRoom(room);
            review = reviewRepository.saveAndFlush(review);
            jdbcTemplate.update("UPDATE reviews SET created_at = ? WHERE id = ?",
                    Timestamp.valueOf(LocalDate.now(clock).minusDays(spec.daysAgo()).atTime(12, 0)), review.getId());
            // What ReviewAspectTagger would store; the tag-once state keeps a provider from re-tagging the demo.
            String hash = HonestyText.sha256(spec.rating() + "|" + spec.text().trim());
            ReviewAspectMention mention = new ReviewAspectMention();
            mention.setReviewId(review.getId());
            mention.setRoomId(room.getId());
            mention.setAspect(spec.aspect());
            mention.setStance(spec.stance());
            mention.setQuote(spec.quote());
            mention.setReviewHash(hash);
            mention.setModel("demo-seed");
            mentionRepository.save(mention);
            ReviewTaggingState state = new ReviewTaggingState();
            state.setReviewId(review.getId());
            state.setRoomId(room.getId());
            state.setReviewHash(hash);
            state.setMentionCount(1);
            state.setModel("demo-seed");
            state.setTaggedAt(LocalDateTime.now(clock));
            taggingStateRepository.save(state);
    }
}
