package com.armastay.config.seed;

import com.armastay.entity.PropertyKind;
import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.RoomImage;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.pricing.HouseStayRules;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.implementations.HotelService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads the demo catalog ({@link DevSeedPlan}) into an empty dev database on first start.
 * If the seed users already exist it does nothing: to load a newer catalog, drop and recreate
 * the database (Flyway rebuilds the schema, then this runner fills it).
 */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
@Order(100)
public class DevDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final ReviewRepository reviewRepository;
    private final HotelService hotelService;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public DevDataSeeder(
            UserRepository userRepository,
            RoomRepository roomRepository,
            ReviewRepository reviewRepository,
            HotelService hotelService,
            JdbcTemplate jdbcTemplate,
            PasswordEncoder passwordEncoder,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.reviewRepository = reviewRepository;
        this.hotelService = hotelService;
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.existsByEmail(DevSeedPlan.MARKER_EMAIL)) {
            log.info("Dev seed data already present ({}), skipping. Drop the database to load the current catalog.",
                    DevSeedPlan.MARKER_EMAIL);
            return;
        }
        if (!DevSeedPlan.catalogAvailable()) {
            // Start the app anyway; the database stays empty until the catalog is built.
            log.warn("Dev seed skipped: seed/catalog.json is missing. Run backend/scripts/seed/build_catalog.py "
                    + "(fetch_sources.py only to refresh its data), then restart.");
            return;
        }

        LocalDate today = LocalDate.now(clock);
        List<User> users = persistUsers(passwordEncoder.encode(DevSeedPlan.SHARED_PASSWORD));
        List<Room> rooms = persistRooms(users);
        int bookingCount = persistBookings(users, rooms, today);
        int reviewCount = persistReviews(users, rooms, today);

        log.info("Dev seed complete: {} users, {} listings, {} bookings, {} reviews. Guest {} · Host {} · "
                        + "Admin seed.admin01@armastay.local. Password in README.",
                users.size(), rooms.size(), bookingCount, reviewCount, DevSeedPlan.MARKER_EMAIL, DevSeedPlan.HOST_EMAIL);
    }

    private List<User> persistUsers(String encodedPassword) {
        List<User> users = new ArrayList<>();
        for (DevSeedPlan.UserSpec spec : DevSeedPlan.users()) {
            User user = new User();
            user.setEmail(spec.email());
            user.setFirstName(spec.firstName());
            user.setLastName(spec.lastName());
            user.setRole(spec.role());
            user.setCountryCode("+374");
            user.setPhoneNumber(spec.phoneNumber());
            user.setFullPhoneNumber("+374" + spec.phoneNumber());
            user.setPassword(encodedPassword);
            // Older than every seeded stay: demo guests are not "new accounts" for the review trust layer.
            user.setCreatedAt(java.time.LocalDateTime.now().minusYears(3));
            users.add(user);
        }
        return userRepository.saveAll(users);
    }

    private List<Room> persistRooms(List<User> users) {
        User host = users.stream()
                .filter(user -> DevSeedPlan.HOST_EMAIL.equals(user.getEmail()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing seed host " + DevSeedPlan.HOST_EMAIL));
        List<Room> rooms = new ArrayList<>();
        for (DevSeedPlan.RoomSpec spec : DevSeedPlan.rooms()) {
            rooms.add(toRoom(spec, host));
        }
        return roomRepository.saveAll(rooms);
    }

    private Room toRoom(DevSeedPlan.RoomSpec spec, User host) {
        Room room = new Room();
        room.setCity(spec.city());
        room.setRoomType(spec.roomType());
        room.setApartmentRooms(spec.apartmentRooms());
        room.setRoomPrice(spec.price());
        room.setRoomDescription(spec.description());
        room.setAddress(spec.address());
        room.setLatitude(spec.latitude());
        room.setLongitude(spec.longitude());
        room.setMaxAdults(spec.maxAdults());
        room.setMaxChildren(spec.maxChildren());
        room.setMaxCapacity(spec.maxCapacity());
        room.setHotelName(spec.hotelName());
        room.setPropertyKind(spec.propertyKind());
        room.setMinNights(spec.minNights());
        room.setCancellationPolicy(spec.cancellationPolicy());
        room.setSecurityDeposit(spec.securityDeposit());
        HouseStayRules.applyDefaults(room);
        room.setModerationStatus(spec.moderationStatus() != null ? spec.moderationStatus() : RoomModerationStatus.APPROVED);

        List<DevSeedPlan.PhotoSpec> photos = spec.photos();
        room.setPrimaryPhoto(photos.get(0).url(), null);
        for (int order = 1; order < photos.size(); order++) {
            RoomImage image = new RoomImage();
            image.setUrl(photos.get(order).url());
            image.setDisplayOrder(order);
            image.setPrimary(false);
            room.addImage(image);
        }

        if (spec.ownerEmail() != null) {
            room.setOwner(host);
        }
        if (spec.propertyKind() == PropertyKind.HOTEL) {
            hotelService.attachToRoom(room, null, spec.hotelName());
        }
        return room;
    }

    /** Plain SQL: these rows are history (past stays) written directly, not bookings made through the app. */
    private int persistBookings(List<User> users, List<Room> rooms, LocalDate today) {
        List<DevSeedPlan.BookingSpec> specs = DevSeedPlan.bookings(today);
        jdbcTemplate.batchUpdate(
                """
                        INSERT INTO bookings (
                            check_in_date, check_out_date, num_of_adults, num_of_children,
                            total_num_of_guest, booking_confirmation_code, total_price, discount,
                            user_id, room_id, status, created_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                specs,
                50,
                (ps, spec) -> {
                    ps.setDate(1, Date.valueOf(spec.checkIn()));
                    ps.setDate(2, Date.valueOf(spec.checkOut()));
                    ps.setInt(3, spec.numOfAdults());
                    ps.setInt(4, spec.numOfChildren());
                    ps.setInt(5, spec.totalGuests());
                    ps.setString(6, spec.confirmationCode());
                    ps.setBigDecimal(7, spec.totalPrice());
                    ps.setBigDecimal(8, spec.discount());
                    ps.setLong(9, users.get(spec.userIndex()).getId());
                    ps.setLong(10, rooms.get(spec.roomIndex()).getId());
                    ps.setString(11, spec.status().name());
                    ps.setTimestamp(12, Timestamp.from(Instant.now(clock)));
                }
        );
        return specs.size();
    }

    private int persistReviews(List<User> users, List<Room> rooms, LocalDate today) {
        List<Review> reviews = new ArrayList<>();
        for (DevSeedPlan.ReviewSpec spec : DevSeedPlan.reviews(today)) {
            Review review = new Review();
            review.setRating(spec.rating());
            review.setComment(spec.comment());
            review.setUser(users.get(spec.userIndex()));
            review.setRoom(rooms.get(spec.roomIndex()));
            reviews.add(review);
        }
        reviewRepository.saveAll(reviews);
        reviewRepository.flush();
        // Reviews are inserted directly, so fill the stored averages that search filters on.
        roomRepository.refreshAllRatingStats();
        return reviews.size();
    }
}
