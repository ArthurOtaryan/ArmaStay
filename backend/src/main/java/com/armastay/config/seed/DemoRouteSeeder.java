package com.armastay.config.seed;

import com.armastay.entity.CancellationPolicy;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.pricing.HouseStayRules;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Demo route (RTE-7, dev only): Yerevan (2 nights) → Dilijan (2) → Sevan (1) for three guests is always found on the
 * nearest dates. The catalog's houses need at least 3 nights and most flats sleep two, so four invented houses
 * (is_demo) sleep four with a one-night minimum. Dilijan gets two houses — the "plan again" after the rollback scene
 * still finds one — and they are created last, so the middle leg has the largest room_id and is held last
 * (RouteBookingSaga holds in room_id order): when it is taken, Yerevan and Sevan are already held and are released.
 */
@Component
@Profile("dev")
@Order(140)
public class DemoRouteSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoRouteSeeder.class);

    record DemoHouse(String name, String city, double latitude, double longitude, int price, String description) {
    }

    /** Order matters: Dilijan last (largest ids). */
    static final List<DemoHouse> HOUSES = List.of(
            new DemoHouse("Kond Courtyard House", "Yerevan", 40.1791, 44.5035, 42,
                    "Demo listing for the route scene. Two bedrooms around a quiet courtyard in old Kond, a walk from Republic Square."),
            new DemoHouse("Sevan Shore Cottage", "Sevan", 40.5562, 44.9618, 34,
                    "Demo listing for the route scene. A cottage five minutes from the beach, sleeps four, one night is fine."),
            new DemoHouse("Haghartsin Forest House", "Dilijan", 40.7468, 44.8739, 38,
                    "Demo listing for the route scene. A wooden house at the forest edge on the road to Haghartsin, sleeps four."),
            new DemoHouse("Parz Lake Cabin", "Dilijan", 40.7372, 44.8861, 46,
                    "Demo listing for the route scene. A cabin on the way to Parz Lake, terrace and fireplace, sleeps four."));

    static final Set<String> NAMES = HOUSES.stream().map(DemoHouse::name).collect(Collectors.toUnmodifiableSet());

    private final RoomRepository roomRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate transactions;
    private final boolean enabled;

    public DemoRouteSeeder(RoomRepository roomRepository, ReviewRepository reviewRepository, UserRepository userRepository,
                           PlatformTransactionManager transactionManager,
                           @Value("${routes.demo.enabled:false}") boolean enabled) {
        this.roomRepository = roomRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.transactions = new TransactionTemplate(transactionManager);
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        Optional<User> host = userRepository.findByEmail(DevSeedPlan.HOST_EMAIL);
        if (host.isEmpty()) {
            log.info("Demo route listings skipped: seed host {} is missing (the dev seed did not run).", DevSeedPlan.HOST_EMAIL);
            return;
        }
        Set<String> existing = roomRepository.findByDemoTrueOrderByIdAsc().stream().map(Room::getHotelName)
                .filter(NAMES::contains).collect(Collectors.toSet());
        if (existing.size() == HOUSES.size()) {
            return;
        }
        Integer created = transactions.execute(status -> create(host.get(), existing));
        log.info("Demo route listings created: {} (Yerevan 2 → Dilijan 2 → Sevan 1 for three guests)", created);
    }

    private int create(User host, Set<String> existing) {
        List<User> reviewers = new ArrayList<>();
        for (int i = 6; i <= 8; i++) {
            userRepository.findByEmail("seed.user%02d@armastay.local".formatted(i)).ifPresent(reviewers::add);
        }
        List<Room> catalog = roomRepository.findAll();
        int created = 0;
        for (DemoHouse house : HOUSES) {
            if (existing.contains(house.name())) {
                continue;
            }
            String photo = catalog.stream()
                    .filter(room -> house.city().equalsIgnoreCase(room.getCity()) && room.getPropertyKind() == PropertyKind.HOUSE)
                    .map(Room::getRoomPhotoUrl).filter(url -> url != null && !url.isBlank()).findFirst()
                    .orElse(null);
            Room room = roomRepository.save(toRoom(house, host, photo));
            reviewers.forEach(reviewer -> addReview(room, reviewer));
            roomRepository.refreshRatingStats(room.getId());
            created++;
        }
        return created;
    }

    private static final String REVIEW = "Demo review: clean, warm and exactly as described.";

    private void addReview(Room room, User reviewer) {
        Review review = new Review();
        review.setRating(5);
        review.setComment(REVIEW);
        review.setUser(reviewer);
        review.setRoom(room);
        reviewRepository.save(review);
    }

    List<DemoListingState> states() {
        List<DemoListingState.ReviewState> reviews = java.util.stream.IntStream.rangeClosed(6, 8)
                .mapToObj(i -> new DemoListingState.ReviewState(DemoListingState.guest(i), REVIEW, null, this::addReview)).toList();
        return HOUSES.stream().map(house -> new DemoListingState(toRoom(house, null, null), false, null, false, null, reviews)).toList();
    }

    static Room toRoom(DemoHouse house, User host, String photo) {
        Room room = new Room();
        room.setHotelName(house.name());
        room.setCity(house.city());
        room.setAddress(house.city() + " (demo)");
        room.setLatitude(house.latitude());
        room.setLongitude(house.longitude());
        room.setRoomType("House");
        room.setPropertyKind(PropertyKind.HOUSE);
        room.setApartmentRooms(2);
        room.setRoomPrice(BigDecimal.valueOf(house.price()));
        room.setRoomDescription(house.description());
        room.setMaxAdults(4);
        room.setMaxChildren(2);
        room.setMaxCapacity(6);
        room.setMinNights(1); // a route stop can be one night
        room.setCancellationPolicy(CancellationPolicy.MODERATE);
        HouseStayRules.applyDefaults(room);
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        room.setPrimaryPhoto(photo, null);
        room.setOwner(host);
        room.setDemo(true);
        return room;
    }
}
