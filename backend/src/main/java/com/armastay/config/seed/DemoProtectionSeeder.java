package com.armastay.config.seed;

import com.armastay.entity.AudienceScope;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventStatus;
import com.armastay.entity.Room;
import com.armastay.entity.RoomProtectionLog;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.EventRepository;
import com.armastay.repository.RoomProtectionLogRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.utils.Utils;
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
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * EVP-7: a ready event-protection scenario for the demo (dev profile only). Two invented events ("Demo: Protection — …")
 * and bookings linked to them, without Stripe payments (a refund is then 0, the flow is the same):
 * <ul>
 *   <li>Yerevan concert — seed.user01 in a protected flat, seed.user02 in an unprotected loft. Admin cancels it →
 *   user01 gets a refund/keep offer, user02 only a note.</li>
 *   <li>Gyumri festival — seed.user03 in a protected room. seed.user04 holds the same room exactly one week later
 *   (not linked). Admin moves the event by +7 days → those dates are taken, refund only; by +14 days → move offered.</li>
 * </ul>
 * Recreated on start when no demo protection event is still active and upcoming; bookings never overwrite taken dates.
 */
@Component
@Profile("dev")
@Order(130)
public class DemoProtectionSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoProtectionSeeder.class);

    public static final String TITLE_PREFIX = "Demo: Protection — ";
    /** Booking codes of the demo stays, so a new demo run can retire the old ones. */
    static final String CODE_PREFIX = "DEMOEVP-";
    static final String CASCADE_FLAT = "Demo: Тихая квартира у Каскада";
    static final String LOFT = "Demo: Honest Loft";
    static final String GYUMRI_ROOMS = "Demo: Old Town Rooms Gyumri";

    static final DemoEventSeeder.DemoEvent CONCERT = new DemoEventSeeder.DemoEvent(TITLE_PREFIX + "Yerevan Open-Air Concert",
            EventCategory.CONCERT, 20, 1, "Yerevan", "Karen Demirchyan Sports and Concert Complex", 8008, AudienceScope.NATIONAL, 4,
            "Demo data: scenario for the admin to cancel the event.", EventStatus.APPROVED);
    static final DemoEventSeeder.DemoEvent FESTIVAL = new DemoEventSeeder.DemoEvent(TITLE_PREFIX + "Gyumri Wine Days",
            EventCategory.FESTIVAL, 27, 2, "Gyumri", "Vardanants Square", null, AudienceScope.NATIONAL, 3,
            "Demo data: scenario for the admin to move the event (+7 days: dates taken, +14 days: move offered).", EventStatus.APPROVED);

    private final EventRepository eventRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final RoomProtectionLogRepository protectionLogRepository;
    private final DemoEventSeeder eventSeeder;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final boolean enabled;

    public DemoProtectionSeeder(EventRepository eventRepository, RoomRepository roomRepository, UserRepository userRepository,
                                BookingRepository bookingRepository, RoomProtectionLogRepository protectionLogRepository,
                                DemoEventSeeder eventSeeder, JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager, Clock clock,
                                @Value("${events.protection.demo.enabled:true}") boolean enabled) {
        this.eventRepository = eventRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
        this.protectionLogRepository = protectionLogRepository;
        this.eventSeeder = eventSeeder;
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
        try {
            transactions.executeWithoutResult(status -> seed());
        } catch (RuntimeException exception) {
            // Demo data must never stop the application from starting.
            log.warn("Demo event protection skipped: {}", exception.getMessage());
        }
    }

    private void seed() {
        LocalDate today = LocalDate.now(clock);
        boolean active = eventRepository.findAll().stream()
                .anyMatch(event -> event.isDemo() && event.getTitle().startsWith(TITLE_PREFIX)
                        && event.getStatus() != null && event.getStatus().isActive() && !event.getEndsOn().isBefore(today));
        if (active) {
            return;
        }
        List<Room> demoRooms = roomRepository.findByDemoTrueOrderByIdAsc();
        Optional<Room> flat = byName(demoRooms, CASCADE_FLAT);
        Optional<Room> loft = byName(demoRooms, LOFT);
        Optional<Room> gyumri = byName(demoRooms, GYUMRI_ROOMS);
        if (flat.isEmpty() || loft.isEmpty() || gyumri.isEmpty()) {
            log.info("Demo event protection skipped: demo listings are missing (DemoHonestySeeder did not run).");
            return;
        }
        Event concert = upsert(eventSeeder.toEvent(CONCERT, today));
        Event festival = upsert(eventSeeder.toEvent(FESTIVAL, today));
        protect(flat.get(), true);
        protect(loft.get(), false);
        protect(gyumri.get(), true);

        // Earlier demo stays still holding dates (kept, moved or unprotected) step aside; nothing is deleted.
        int retired = jdbcTemplate.update("UPDATE bookings SET status = 'CANCELLED' WHERE booking_confirmation_code LIKE ? "
                + "AND status IN ('CONFIRMED', 'PENDING_PAYMENT')", CODE_PREFIX + "%");
        // Three nights: the demo listings are houses with the default minimum stay (HouseStayRules), and a move is
        // checked against the same rules as a new booking.
        int created = 0;
        created += book("seed.user01@armastay.local", flat.get(), concert, concert.getStartsOn().minusDays(1), concert.getStartsOn().plusDays(2));
        created += book("seed.user02@armastay.local", loft.get(), concert, concert.getStartsOn().minusDays(1), concert.getStartsOn().plusDays(2));
        created += book("seed.user03@armastay.local", gyumri.get(), festival, festival.getStartsOn(), festival.getStartsOn().plusDays(3));
        created += book("seed.user04@armastay.local", gyumri.get(), null, festival.getStartsOn().plusDays(7), festival.getStartsOn().plusDays(10));
        log.info("Demo event protection: 2 events ({}, {}) and {} bookings created ({} earlier demo stays retired).",
                concert.getId(), festival.getId(), created, retired);
    }

    /** Same demo title, date and city as an earlier run (e.g. cancelled today): approve it again instead of a duplicate. */
    private Event upsert(Event fresh) {
        Event event = eventRepository.findByTitleNormalizedAndStartsOnAndCity(fresh.getTitleNormalized(), fresh.getStartsOn(), fresh.getCity())
                .orElse(fresh);
        event.setEndsOn(fresh.getEndsOn());
        event.setStatus(EventStatus.APPROVED);
        event.setOriginalStartsOn(null);
        event.setOriginalEndsOn(null);
        event.setStatusChangedAt(null);
        event.setStatusChangedBy(null);
        event.setStatusReason(null);
        event.setMissingFromSourceSince(null);
        return eventRepository.save(event);
    }

    private static Optional<Room> byName(List<Room> rooms, String name) {
        return rooms.stream().filter(room -> name.equals(room.getHotelName())).findFirst();
    }

    private void protect(Room room, boolean on) {
        if (room.isEventProtection() == on) {
            return;
        }
        room.setEventProtection(on);
        roomRepository.save(room);
        RoomProtectionLog entry = new RoomProtectionLog();
        entry.setRoomId(room.getId());
        entry.setEnabled(on);
        entry.setChangedBy(room.getOwner() == null ? null : room.getOwner().getId());
        entry.setChangedAt(LocalDateTime.now(clock));
        protectionLogRepository.save(entry);
    }

    /** A confirmed stay without a Stripe payment; skipped when the dates are already taken (e.g. a kept older demo). */
    private int book(String guestEmail, Room room, Event event, LocalDate checkIn, LocalDate checkOut) {
        Optional<User> guest = userRepository.findByEmail(guestEmail);
        if (guest.isEmpty() || !checkIn.isAfter(LocalDate.now(clock))) {
            return 0;
        }
        Integer overlapping = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE room_id = ? AND status IN ('CONFIRMED', 'PENDING_PAYMENT') "
                        + "AND check_in_date < ? AND check_out_date > ?",
                Integer.class, room.getId(), checkOut, checkIn);
        if (overlapping != null && overlapping > 0) {
            return 0;
        }
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        Booking booking = new Booking();
        booking.setUser(guest.get());
        booking.setRoom(room);
        booking.setCheckInDate(checkIn);
        booking.setCheckOutDate(checkOut);
        booking.setNumOfAdults(2);
        booking.setNumOfChildren(0);
        booking.setTotalNumOfGuest(2);
        booking.setTotalPrice(room.getRoomPrice().multiply(BigDecimal.valueOf(nights)));
        booking.setBookingConfirmationCode(CODE_PREFIX + Utils.generateRandomConfirmationCode(6));
        booking.setStatus(BookingStatus.CONFIRMED);
        if (event != null) {
            booking.setLinkedEventId(event.getId());
            booking.setEventProtected(room.isEventProtection());
        }
        bookingRepository.save(booking);
        return 1;
    }
}
