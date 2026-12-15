package com.armastay.config.seed;

import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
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

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Demo for "11 days in Armenia in one message" (SUG-7, dev only). A suggested trip may stop for one night anywhere,
 * but the catalog's houses need at least three nights and some towns have only a few flats. One invented house
 * (is_demo, sleeps four, one night is fine) in every town guests sleep in — the three of the route demo
 * ({@link DemoRouteSeeder}: Yerevan, Sevan, Dilijan) plus these nine — so every suggested stop has a free stay on the
 * nearest dates. Created once; booked dates are left as they are.
 */
@Component
@Profile("dev")
@Order(145)
public class DemoTripSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoTripSeeder.class);

    static final List<DemoRouteSeeder.DemoHouse> HOUSES = List.of(
            new DemoRouteSeeder.DemoHouse("Kasakh Gorge Guesthouse", "Ashtarak", 40.3012, 44.3605, 32,
                    "Demo listing for the trip scene. Rooms above the Kasakh gorge, on the way to Saghmosavank and Amberd; one night is fine."),
            new DemoRouteSeeder.DemoHouse("Gavar Lakeside House", "Gavar", 40.3561, 45.1288, 30,
                    "Demo listing for the trip scene. A family house near Noratus and the lake shore, sleeps four."),
            new DemoRouteSeeder.DemoHouse("Ijevan Vineyard House", "Ijevan", 40.8781, 45.1465, 36,
                    "Demo listing for the trip scene. A house among the Tavush hills with a terrace, sleeps four."),
            new DemoRouteSeeder.DemoHouse("Debed View Guesthouse", "Vanadzor", 40.8102, 44.4931, 33,
                    "Demo listing for the trip scene. A base for Haghpat and Sanahin, sleeps four, one night is fine."),
            new DemoRouteSeeder.DemoHouse("Kumayri Courtyard House", "Gyumri", 40.7921, 43.8468, 37,
                    "Demo listing for the trip scene. A black-tuff house in the old Kumayri quarter, sleeps four."),
            new DemoRouteSeeder.DemoHouse("Ropeway Chalet", "Tsaghkadzor", 40.5318, 44.7201, 44,
                    "Demo listing for the trip scene. A chalet a walk from the ropeway and Kecharis, sleeps four."),
            new DemoRouteSeeder.DemoHouse("Arpa Valley Cottage", "Jermuk", 39.8396, 45.6701, 40,
                    "Demo listing for the trip scene. A cottage near the mineral springs, a base for Noravank and Areni."),
            new DemoRouteSeeder.DemoHouse("Old Goris Stone House", "Goris", 39.5101, 46.3402, 35,
                    "Demo listing for the trip scene. A stone house in old Goris, a base for Tatev and Khndzoresk."),
            new DemoRouteSeeder.DemoHouse("Khustup Foot Guesthouse", "Kapan", 39.2089, 46.4031, 31,
                    "Demo listing for the trip scene. A guesthouse under Mount Khustup, sleeps four, one night is fine."));

    static final Set<String> NAMES = HOUSES.stream().map(DemoRouteSeeder.DemoHouse::name).collect(Collectors.toUnmodifiableSet());

    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate transactions;
    private final boolean enabled;

    public DemoTripSeeder(RoomRepository roomRepository, UserRepository userRepository,
                          PlatformTransactionManager transactionManager,
                          @Value("${trips.demo.enabled:false}") boolean enabled) {
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.transactions = new TransactionTemplate(transactionManager);
        this.enabled = enabled;
    }

    List<DemoListingState> states() {
        return HOUSES.stream().map(house -> new DemoListingState(DemoRouteSeeder.toRoom(house, null, null), false, null, false,
                null, List.of())).toList();
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        Optional<User> host = userRepository.findByEmail(DevSeedPlan.HOST_EMAIL);
        if (host.isEmpty()) {
            log.info("Demo trip listings skipped: seed host {} is missing (the dev seed did not run).", DevSeedPlan.HOST_EMAIL);
            return;
        }
        Set<String> existing = roomRepository.findByDemoTrueOrderByIdAsc().stream().map(Room::getHotelName)
                .filter(NAMES::contains).collect(Collectors.toSet());
        if (existing.size() == HOUSES.size()) {
            return;
        }
        Integer created = transactions.execute(status -> {
            List<Room> catalog = roomRepository.findAll();
            int count = 0;
            for (DemoRouteSeeder.DemoHouse house : HOUSES) {
                if (existing.contains(house.name())) {
                    continue;
                }
                String photo = catalog.stream()
                        .filter(room -> house.city().equalsIgnoreCase(room.getCity()))
                        .sorted((a, b) -> Boolean.compare(b.getPropertyKind() == PropertyKind.HOUSE, a.getPropertyKind() == PropertyKind.HOUSE))
                        .map(Room::getRoomPhotoUrl).filter(url -> url != null && !url.isBlank()).findFirst().orElse(null);
                roomRepository.save(DemoRouteSeeder.toRoom(house, host.get(), photo));
                count++;
            }
            return count;
        });
        log.info("Demo trip listings created: {} (one-night stays in every town of the trip suggestions)", created);
    }
}
