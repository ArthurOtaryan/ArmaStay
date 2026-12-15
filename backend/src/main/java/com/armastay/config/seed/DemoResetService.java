package com.armastay.config.seed;

import com.armastay.amenities.AmenityService;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.entity.ListingClaim;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.PriceAdjustment;
import com.armastay.entity.PriceAdjustmentStatus;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.RoomProtectionLog;
import com.armastay.entity.User;
import com.armastay.honesty.HonestyAspect;
import com.armastay.honesty.HonestyBackfill;
import com.armastay.honesty.HonestyReportService;
import com.armastay.honesty.HonestyText;
import com.armastay.pricing.PriceSuggestionService;
import com.armastay.repository.EventRepository;
import com.armastay.repository.ListingClaimRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.PriceAdjustmentRepository;
import com.armastay.repository.RoomProtectionLogRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.routes.RoutePlan;
import com.armastay.routes.RoutePlanner;
import com.armastay.routes.RouteRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * "Prepare the demo" (PRD-5, dev only): removes what rehearsals left behind and brings every scene back with dates
 * from today.
 * <p>Demo data is exactly: the accounts of {@link DevSeedPlan#users()}, listings with is_demo that belong to the seed
 * host (and the price decisions of all his listings), and events with is_demo. Everything that belongs to anyone else stays as it is, even when it points at demo
 * data; what could not be reset because of that is reported as a warning. The seeded history (bookings "SEED-…", the
 * catalog, its reviews), chats and messages stay too.
 * <ul>
 *   <li>Listings are restored in place, never deleted.</li>
 *   <li>An event that someone else's booking, protection case or decided price depends on is not touched. One that
 *       only open price suggestions of other listings mention is retired (REJECTED), so those rows do not change.</li>
 *   <li>Nothing starts without the exact name of the database, typed by whoever saw the {@link Preview}. The server
 *   checks it, so a button, a script and a plain request are all covered.</li>
 *   <li>Removing and restoring is one transaction. The scenes are then built by the ordinary seeders, and each is
 *       checked; running the reset again is always safe.</li>
 * </ul>
 */
@Service
@Profile("dev & !prod")
@ConditionalOnProperty(name = "demo.reset.enabled", havingValue = "true")
public class DemoResetService {

    private static final Logger log = LoggerFactory.getLogger(DemoResetService.class);
    /** Bookings of the dev seed (history behind the reviews), see DevSeedPlan. */
    private static final String SEED_CODES = "SEED-%";
    private static final String PRICE_EVENT = "Demo: Armenian Rock Arena Show";

    /** @param note why the scene is not ready, or the date it needs; may be null */
    public record Scene(String id, boolean ready, String note) {
    }

    /**
     * @param removed     how many rows were removed, by kind
     * @param warnings    codes with a number or a name: what was kept for someone else or still needs attention
     * @param concertDate the date to use in the concierge scene
     * @param modelQueued listings whose promises the model is reading again in the background
     */
    public record Result(Map<String, Integer> removed, List<Warning> warnings, List<Scene> scenes, LocalDate concertDate,
                         List<String> modelQueued) {
    }

    /**
     * @param database     where the reset would run; its name must be typed to confirm
     * @param rows         rows that would be removed, by kind (data computed from them, such as review tags, is not counted)
     * @param testPayments of them, bookings and routes with a Stripe payment that would not be refunded
     */
    public record Preview(String database, Map<String, Integer> rows, int total, int testPayments) {
    }

    public record Warning(String code, String detail) {
    }

    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final EventRepository eventRepository;
    private final ListingClaimRepository claimRepository;
    private final ListingHonestyReportRepository reportRepository;
    private final RoomProtectionLogRepository protectionLogRepository;
    private final PriceAdjustmentRepository adjustmentRepository;
    private final PriceSuggestionService priceSuggestions;
    private final HonestyReportService honestyReports;
    private final HonestyBackfill backfill;
    private final AmenityService amenityService;
    private final RoutePlanner routePlanner;
    private final DemoEventSeeder eventSeeder;
    private final DemoHonestySeeder honestySeeder;
    private final DemoProtectionSeeder protectionSeeder;
    private final DemoRouteSeeder routeSeeder;
    private final DemoTripSeeder tripSeeder;
    private final DemoAmenitySeeder amenitySeeder;
    private final DemoConciergeSeeder conciergeSeeder;
    private final DemoFavoritesSeeder favoritesSeeder;
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final String stripeKey;
    private final long modelDelayMs;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public DemoResetService(UserRepository userRepository, RoomRepository roomRepository, EventRepository eventRepository,
                            ListingClaimRepository claimRepository, ListingHonestyReportRepository reportRepository,
                            RoomProtectionLogRepository protectionLogRepository, PriceAdjustmentRepository adjustmentRepository,
                            PriceSuggestionService priceSuggestions, HonestyReportService honestyReports,
                            HonestyBackfill backfill, AmenityService amenityService, RoutePlanner routePlanner,
                            DemoEventSeeder eventSeeder, DemoHonestySeeder honestySeeder, DemoProtectionSeeder protectionSeeder,
                            DemoRouteSeeder routeSeeder, DemoTripSeeder tripSeeder, DemoAmenitySeeder amenitySeeder,
                            DemoConciergeSeeder conciergeSeeder, DemoFavoritesSeeder favoritesSeeder, JdbcTemplate jdbc,
                            PlatformTransactionManager transactionManager, Clock clock,
                            @Value("${stripe.secret.key:}") String stripeKey,
                            @Value("${honesty.demo.delay-ms:2500}") long modelDelayMs) {
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.eventRepository = eventRepository;
        this.claimRepository = claimRepository;
        this.reportRepository = reportRepository;
        this.protectionLogRepository = protectionLogRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.priceSuggestions = priceSuggestions;
        this.honestyReports = honestyReports;
        this.backfill = backfill;
        this.amenityService = amenityService;
        this.routePlanner = routePlanner;
        this.eventSeeder = eventSeeder;
        this.honestySeeder = honestySeeder;
        this.protectionSeeder = protectionSeeder;
        this.routeSeeder = routeSeeder;
        this.tripSeeder = tripSeeder;
        this.amenitySeeder = amenitySeeder;
        this.conciergeSeeder = conciergeSeeder;
        this.favoritesSeeder = favoritesSeeder;
        this.jdbc = jdbc;
        this.sql = new NamedParameterJdbcTemplate(jdbc);
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.stripeKey = stripeKey;
        this.modelDelayMs = modelDelayMs;
    }

    private DemoEgyptSeeder egyptSeeder;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setEgyptSeeder(DemoEgyptSeeder egyptSeeder) {
        this.egyptSeeder = egyptSeeder;
    }

    /** The database this server is connected to, as MySQL names it. */
    public String database() {
        return jdbc.queryForObject("SELECT DATABASE()", String.class);
    }

    /** What {@link #reset} would remove right now. Changes nothing. */
    public Preview preview() {
        return transactions.execute(status -> {
            status.setRollbackOnly(); // reading only; this makes sure of it
            Map<String, User> demoUsers = demoUsers();
            User host = host(demoUsers);
            List<Room> rooms = demoRooms(host);
            MapSqlParameterSource ids = ids(demoUsers, host, rooms);
            Map<String, Integer> rows = new LinkedHashMap<>();
            REMOVALS.forEach(removal -> rows.put(removal.kind(), count("SELECT COUNT(*) FROM " + removal.from(), ids)));
            Map<String, DemoListingState> states = states();
            int reviews = 0;
            for (Room room : restorable(rooms, states)) {
                reviews += reviews(room, states.get(room.getHotelName()), demoUsers, ids).extra().size();
            }
            rows.put("reviews", reviews);
            rows.put("hostReplies", count("SELECT COUNT(*) FROM " + HOST_REPLIES, ids));
            return new Preview(database(), rows, rows.values().stream().mapToInt(Integer::intValue).sum(), paid(ids));
        });
    }

    /**
     * @param confirmedDatabase the name typed by the person who saw {@link #preview}; must be exactly this server's database
     * @throws IllegalArgumentException when it is not; nothing was changed
     * @throws IllegalStateException    when nothing was changed: another reset is running, no seed users, or live Stripe payments
     */
    public Result reset(String confirmedDatabase) {
        String database = database();
        if (database == null || !database.equals(confirmedDatabase)) {
            throw new IllegalArgumentException("To confirm, send the exact name of the database. Nothing was changed");
        }
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("A demo reset is already running");
        }
        try {
            return doReset();
        } finally {
            running.set(false);
        }
    }

    private Map<String, User> demoUsers() {
        return DevSeedPlan.users().stream()
                .map(spec -> userRepository.findByEmail(spec.email())).flatMap(Optional::stream)
                .collect(Collectors.toMap(User::getEmail, Function.identity()));
    }

    private static User host(Map<String, User> demoUsers) {
        User host = demoUsers.get(DevSeedPlan.HOST_EMAIL);
        if (host == null) {
            throw new IllegalStateException("The dev seed users are missing: start with the dev profile on an empty database");
        }
        return host;
    }

    private static MapSqlParameterSource ids(Map<String, User> demoUsers, User host, List<Room> rooms) {
        return new MapSqlParameterSource()
                .addValue("users", demoUsers.values().stream().map(User::getId).toList())
                .addValue("host", host.getId())
                .addValue("seedCodes", SEED_CODES)
                // IN () is not valid SQL; no listing has id -1
                .addValue("rooms", rooms.isEmpty() ? List.of(-1L) : rooms.stream().map(Room::getId).toList());
    }

    private Result doReset() {
        Map<String, User> demoUsers = demoUsers();
        User host = host(demoUsers);
        Map<String, Integer> removed = new LinkedHashMap<>();
        List<Warning> warnings = new ArrayList<>();
        Set<Long> untouchable = new HashSet<>();

        transactions.executeWithoutResult(status -> {
            List<Room> rooms = demoRooms(host);
            MapSqlParameterSource ids = ids(demoUsers, host, rooms);
            refuseLivePayments(ids, warnings);
            remove(ids, removed, untouchable);
            removed.put("reviews", restore(rooms, demoUsers, ids));
            // Not deleted, only emptied: the review stays, the demo host's answer under it goes.
            removed.put("hostReplies", sql.update("UPDATE reviews v JOIN rooms r ON r.id = v.room_id "
                    + "SET v.host_reply = NULL, v.host_reply_at = NULL WHERE r.owner_id = :host AND v.host_reply IS NOT NULL", ids));
        });

        eventSeeder.recreate(untouchable);
        honestySeeder.createMissing(host, demoRooms(host).stream().map(Room::getHotelName).filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        List<Event> kept = eventRepository.findAllById(untouchable);
        if (kept.stream().noneMatch(this::blocksProtection)) {
            protectionSeeder.run();
        }
        routeSeeder.run();
        tripSeeder.run();
        amenitySeeder.restoreHeatDemo(); // not run(): it also fills amenities of listings that are not demo
        conciergeSeeder.run();
        List<String> queued = recomputeHonesty(demoRooms(host), warnings);
        favoritesSeeder.run();
        acceptEventPrice(host);
        if (egyptSeeder != null) {
            egyptSeeder.restore();
        }

        LocalDate today = LocalDate.now(clock);
        kept.stream().filter(event -> !event.getEndsOn().isBefore(today) && event.getStatus() != EventStatus.REJECTED)
                .forEach(event -> warnings.add(new Warning("EVENT_KEPT", event.getTitle() + " (" + event.getStartsOn() + ")")));
        List<Room> rooms = demoRooms(host);
        int others = rooms.isEmpty() ? 0 : count("""
                SELECT COUNT(*) FROM bookings WHERE room_id IN (:rooms) AND user_id NOT IN (:users)
                AND status IN ('CONFIRMED', 'PENDING_PAYMENT') AND check_out_date > :today""", new MapSqlParameterSource()
                .addValue("rooms", rooms.stream().map(Room::getId).toList())
                .addValue("users", demoUsers.values().stream().map(User::getId).toList())
                .addValue("today", today));
        if (others > 0) {
            warnings.add(new Warning("BOOKINGS_KEPT", String.valueOf(others)));
        }
        Optional<Event> concert = concert();
        Result result = new Result(removed, warnings, scenes(host, demoUsers, rooms, concert, queued),
                concert.map(Event::getStartsOn).orElse(null), queued);
        log.info("Demo reset: {}", result);
        return result;
    }

    /** The protection seeder would stop at an upcoming event, and would approve again one with the new dates. */
    private boolean blocksProtection(Event kept) {
        LocalDate today = LocalDate.now(clock);
        return kept.getTitle().startsWith(DemoProtectionSeeder.TITLE_PREFIX)
                && (kept.getStatus().isActive() && !kept.getEndsOn().isBefore(today)
                || kept.getStartsOn().equals(today.plusDays(DemoProtectionSeeder.CONCERT.startsInDays()))
                || kept.getStartsOn().equals(today.plusDays(DemoProtectionSeeder.FESTIVAL.startsInDays())));
    }

    // ---------------------------------------------------------------- removing

    /** Bookings and routes to remove that have a Stripe payment. */
    private int paid(MapSqlParameterSource ids) {
        return count("SELECT COUNT(*) FROM bookings b WHERE " + DEMO_BOOKING + " AND b.payment_intent_id IS NOT NULL", ids)
                + count("SELECT COUNT(*) FROM itineraries WHERE guest_id IN (:users) AND payment_intent_id IS NOT NULL", ids);
    }

    /** Payments are not refunded here, so only test payments may lose their booking. */
    private void refuseLivePayments(MapSqlParameterSource ids, List<Warning> warnings) {
        int paid = paid(ids);
        if (paid == 0) {
            return;
        }
        if (stripeKey == null || !(stripeKey.startsWith("sk_test_") || stripeKey.startsWith("rk_test_"))) {
            throw new IllegalStateException("Demo accounts have Stripe payments, but the Stripe key is not a test key. Nothing was changed");
        }
        warnings.add(new Warning("TEST_PAYMENTS", String.valueOf(paid)));
    }

    /**
     * One kind of rows to remove. The preview counts and the reset deletes with the same condition, so the numbers the
     * admin confirms are the numbers of deleted rows.
     *
     * @param alias what to delete from {@code from}; null = the rows go by ON DELETE CASCADE and are only counted
     */
    private record Removal(String kind, String alias, String from) {
    }

    /** Replies of the demo host under reviews of the demo host's listings (emptied by the reset, not deleted). */
    private static final String HOST_REPLIES =
            "reviews v JOIN rooms r ON r.id = v.room_id WHERE r.owner_id = :host AND v.host_reply IS NOT NULL";

    private static final String DEMO_BOOKING = "b.user_id IN (:users) AND b.booking_confirmation_code NOT LIKE :seedCodes";
    /** A booking that stays after the reset. */
    private static final String KEPT_BOOKING =
            "(b.user_id NOT IN (:users) OR b.booking_confirmation_code IS NULL OR b.booking_confirmation_code LIKE :seedCodes)";

    /** In this order: what only goes by cascade is counted before its parent is deleted. */
    private static final List<Removal> REMOVALS = List.of(
            new Removal("cases", null, "event_protection_cases c JOIN bookings b ON b.id = c.booking_id WHERE " + DEMO_BOOKING),
            new Removal("signals", null, "booking_signals s JOIN bookings b ON b.id = s.booking_id WHERE " + DEMO_BOOKING),
            new Removal("routeLegs", null, "itinerary_legs l JOIN itineraries i ON i.id = l.itinerary_id WHERE i.guest_id IN (:users)"),
            new Removal("routeSteps", null, "itinerary_saga_steps t JOIN itineraries i ON i.id = t.itinerary_id WHERE i.guest_id IN (:users)"),
            new Removal("routes", "i", "itineraries i WHERE i.guest_id IN (:users)"),
            new Removal("bookings", "b", "bookings b WHERE " + DEMO_BOOKING),
            new Removal("favorites", "f", "favorites f WHERE f.user_id IN (:users)"),
            new Removal("prices", "p", "price_adjustments p JOIN rooms r ON r.id = p.room_id WHERE r.owner_id = :host"),
            new Removal("blocks", "k", "stay_blocks k WHERE k.room_id IN (:rooms)"),
            // State of the demo listings themselves. Reviews written by others keep their disputes and decisions.
            new Removal("disputes", "d", "review_disputes d JOIN reviews v ON v.id = d.review_id "
                    + "WHERE d.room_id IN (:rooms) AND v.user_id IN (:users)"),
            new Removal("decisions", "t", "review_trust_decisions t JOIN reviews v ON v.id = t.review_id "
                    + "WHERE v.room_id IN (:rooms) AND v.user_id IN (:users)"),
            new Removal("bursts", "u", "listing_review_bursts u WHERE u.room_id IN (:rooms) "
                    + "AND NOT EXISTS (SELECT 1 FROM reviews v WHERE v.room_id = u.room_id AND v.user_id NOT IN (:users))"),
            new Removal("overrides", "o", "honesty_flag_overrides o WHERE o.room_id IN (:rooms)"),
            // Written for the state before the reset (preview); the rows above are gone when it deletes, so it means the same.
            new Removal("events", "e", "events e WHERE e.is_demo = TRUE "
                    + "AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.linked_event_id = e.id AND " + KEPT_BOOKING + ") "
                    + "AND NOT EXISTS (SELECT 1 FROM event_protection_cases c JOIN bookings b ON b.id = c.booking_id "
                    + "WHERE c.event_id = e.id AND " + KEPT_BOOKING + ") "
                    + "AND NOT EXISTS (SELECT 1 FROM price_adjustments p JOIN rooms r ON r.id = p.room_id "
                    + "WHERE p.event_id = e.id AND (r.owner_id IS NULL OR r.owner_id <> :host))"));

    private void remove(MapSqlParameterSource ids, Map<String, Integer> removed, Set<Long> untouchable) {
        for (Removal removal : REMOVALS) {
            if (removal.kind().equals("events")) {
                retireEvents(ids, untouchable);
            }
            removed.put(removal.kind(), removal.alias() == null ? count("SELECT COUNT(*) FROM " + removal.from(), ids)
                    : sql.update("DELETE " + removal.alias() + " FROM " + removal.from(), ids));
        }
    }

    /** Finds the events somebody else depends on, and hides those that only open suggestions of other listings mention. */
    private void retireEvents(MapSqlParameterSource ids, Set<Long> untouchable) {
        untouchable.addAll(sql.queryForList("""
                SELECT e.id FROM events e WHERE e.is_demo = TRUE AND (
                    EXISTS (SELECT 1 FROM bookings b WHERE b.linked_event_id = e.id)
                    OR EXISTS (SELECT 1 FROM event_protection_cases c WHERE c.event_id = e.id)
                    OR EXISTS (SELECT 1 FROM price_adjustments p WHERE p.event_id = e.id AND p.status IN ('ACCEPTED', 'REJECTED')))
                """, ids, Long.class));
        MapSqlParameterSource kept = new MapSqlParameterSource("kept", untouchable.isEmpty() ? List.of(-1L) : untouchable);
        sql.update("UPDATE events SET status = 'REJECTED', original_starts_on = NULL, original_ends_on = NULL, "
                + "status_changed_at = NULL, status_changed_by = NULL, status_reason = NULL, missing_from_source_since = NULL "
                + "WHERE is_demo = TRUE AND id NOT IN (:kept) AND id IN (SELECT event_id FROM price_adjustments WHERE event_id IS NOT NULL)", kept);
    }

    // ---------------------------------------------------------------- restoring listings

    /** The first listing of each known name; a renamed or duplicated one is left alone. */
    private static List<Room> restorable(List<Room> rooms, Map<String, DemoListingState> states) {
        Set<String> done = new HashSet<>();
        return rooms.stream().filter(room -> states.containsKey(room.getHotelName()) && done.add(room.getHotelName())).toList();
    }

    /** @return how many extra reviews were removed */
    private int restore(List<Room> rooms, Map<String, User> demoUsers, MapSqlParameterSource ids) {
        Map<String, DemoListingState> states = states();
        int extraReviews = 0;
        for (Room room : restorable(rooms, states)) {
            DemoListingState state = states.get(room.getHotelName());
            copyFields(state.template(), room);
            if (room.isEventProtection() != state.protection()) {
                room.setEventProtection(state.protection());
                RoomProtectionLog entry = new RoomProtectionLog();
                entry.setRoomId(room.getId());
                entry.setEnabled(state.protection());
                entry.setChangedBy(room.getOwner().getId());
                entry.setChangedAt(LocalDateTime.now(clock));
                protectionLogRepository.save(entry);
            }
            roomRepository.saveAndFlush(room);
            if (state.amenities() != null) {
                amenityService.replace(room.getId(), state.amenities());
            }
            amenityService.snapshotApproved(room.getId());
            restoreClaim(room, state);
            extraReviews += restoreReviews(room, state, demoUsers, ids);
            roomRepository.refreshRatingStats(room.getId());
        }
        return extraReviews;
    }

    private Map<String, DemoListingState> states() {
        List<DemoListingState> all = new ArrayList<>(honestySeeder.states());
        all.addAll(routeSeeder.states());
        all.addAll(tripSeeder.states());
        all.add(amenitySeeder.state());
        all.addAll(conciergeSeeder.states());
        return all.stream().collect(Collectors.toMap(DemoListingState::name, Function.identity()));
    }

    /** What a host or an admin can edit. Photos stay. */
    private static void copyFields(Room from, Room to) {
        to.setRoomDescription(from.getRoomDescription());
        to.setRoomPrice(from.getRoomPrice());
        to.setCity(from.getCity());
        to.setAddress(from.getAddress());
        to.setLatitude(from.getLatitude());
        to.setLongitude(from.getLongitude());
        to.setRoomType(from.getRoomType());
        to.setPropertyKind(from.getPropertyKind());
        to.setApartmentRooms(from.getApartmentRooms());
        to.setMaxAdults(from.getMaxAdults());
        to.setMaxChildren(from.getMaxChildren());
        to.setMaxCapacity(from.getMaxCapacity());
        to.setMinNights(from.getMinNights());
        to.setCheckInTime(from.getCheckInTime());
        to.setCheckOutTime(from.getCheckOutTime());
        to.setCancellationPolicy(from.getCancellationPolicy());
        to.setSecurityDeposit(from.getSecurityDeposit());
        to.setModerationStatus(RoomModerationStatus.APPROVED);
        to.setModerationNote(null);
    }

    private void restoreClaim(Room room, DemoListingState state) {
        if (state.needsModel()) {
            return; // recomputeHonesty asks the model when the description has changed
        }
        String hash = HonestyText.sha256(room.getRoomDescription());
        List<ListingClaim> stored = claimRepository.findByRoomIdOrderByIdAsc(room.getId());
        boolean same = state.claim() == null ? stored.isEmpty() : stored.size() == 1
                && state.claim().quote().equals(stored.get(0).getSourceQuote()) && hash.equals(stored.get(0).getDescriptionHash());
        // A seeded listing without a stored promise (route, trip) may have promises the model read from the same text.
        if (same || (state.claim() == null && stored.stream().allMatch(claim -> hash.equals(claim.getDescriptionHash())))) {
            return;
        }
        claimRepository.deleteByRoomId(room.getId());
        claimRepository.flush();
        if (state.claim() != null) {
            ListingClaim claim = new ListingClaim();
            claim.setRoomId(room.getId());
            claim.setAspect(HonestyAspect.NOISE);
            claim.setClaimText(state.claim().quote());
            claim.setSourceQuote(state.claim().quote());
            claim.setDescriptionHash(hash);
            claim.setModel(state.claim().model());
            claimRepository.saveAndFlush(claim);
        }
    }

    /** Demo guests' reviews: extra ones go, missing ones come back, dates count from today. Other reviews stay. */
    private int restoreReviews(Room room, DemoListingState state, Map<String, User> demoUsers, MapSqlParameterSource ids) {
        Reviews found = reviews(room, state, demoUsers, ids);
        found.extra().forEach(id -> jdbc.update("DELETE FROM reviews WHERE id = ?", id));
        for (DemoListingState.ReviewState review : state.reviews()) {
            User guest = demoUsers.get(review.guestEmail());
            if (guest == null) {
                continue;
            }
            Long id = found.existing().get(guest.getId() + "|" + review.text());
            if (id == null) {
                review.add().accept(room, guest);
            } else if (review.daysAgo() != null) {
                jdbc.update("UPDATE reviews SET created_at = ? WHERE id = ?",
                        Timestamp.valueOf(LocalDate.now(clock).minusDays(review.daysAgo()).atTime(12, 0)), id);
            }
        }
        return found.extra().size();
    }

    /** @param existing seeded reviews by "user id|text"; @param extra demo guests' other reviews */
    private record Reviews(Map<String, Long> existing, List<Long> extra) {
    }

    private Reviews reviews(Room room, DemoListingState state, Map<String, User> demoUsers, MapSqlParameterSource ids) {
        Map<String, Long> existing = new HashMap<>();
        List<Long> extra = new ArrayList<>();
        Set<String> wanted = state.reviews().stream().filter(review -> demoUsers.containsKey(review.guestEmail()))
                .map(review -> demoUsers.get(review.guestEmail()).getId() + "|" + review.text()).collect(Collectors.toSet());
        sql.query("SELECT id, user_id, comment FROM reviews WHERE room_id = :room AND user_id IN (:users) ORDER BY id",
                new MapSqlParameterSource(ids.getValues()).addValue("room", room.getId()), row -> {
                    String key = row.getLong("user_id") + "|" + row.getString("comment");
                    if (!wanted.contains(key) || existing.putIfAbsent(key, row.getLong("id")) != null) {
                        extra.add(row.getLong("id"));
                    }
                });
        return new Reviews(existing, extra);
    }

    // ---------------------------------------------------------------- computed data

    /** Stored promises and tags are enough unless a description was changed; then the model reads it again in the background. */
    private List<String> recomputeHonesty(List<Room> rooms, List<Warning> warnings) {
        Set<String> byModel = honestySeeder.states().stream().map(DemoListingState::name).collect(Collectors.toSet());
        List<Room> again = new ArrayList<>();
        for (Room room : rooms) {
            Optional<ListingHonestyReport> report = reportRepository.findById(room.getId());
            if (byModel.contains(room.getHotelName()) && needsModel(room, report)) {
                again.add(room);
            } else if (report.isPresent() || !claimRepository.findByRoomIdOrderByIdAsc(room.getId()).isEmpty()) {
                honestyReports.reaggregate(room.getId());
            }
        }
        List<String> names = again.stream().map(Room::getHotelName).toList();
        if (again.isEmpty()) {
            return names;
        }
        if (backfill.tryStart()) {
            backfill.runFor(again.stream().map(Room::getId).toList(), modelDelayMs);
            return names;
        }
        warnings.add(new Warning("HONESTY_BUSY", String.join(", ", names)));
        return List.of();
    }

    private boolean needsModel(Room room, Optional<ListingHonestyReport> report) {
        String hash = HonestyText.sha256(room.getRoomDescription());
        // report_json holds the hash of the description it was built from (StoredReport).
        return report.isEmpty() || !report.get().getReportJson().contains(hash)
                || claimRepository.findByRoomIdOrderByIdAsc(room.getId()).stream().anyMatch(claim -> !hash.equals(claim.getDescriptionHash()));
    }

    /** One accepted event price, so the price traffic light has an example; made by the same service the host uses. */
    private void acceptEventPrice(User host) {
        List<Long> own = roomRepository.findAll().stream()
                .filter(room -> room.getOwner() != null && room.getOwner().getId().equals(host.getId())).map(Room::getId).toList();
        priceSuggestions.runFor(own);
        acceptedPriceRoom(host).ifPresent(room -> adjustments(room).stream()
                .filter(price -> price.getStatus() == PriceAdjustmentStatus.SUGGESTED && isPriceEvent(price)).findFirst()
                .ifPresent(price -> priceSuggestions.decide(host, room.getId(), price.getId(), true)));
    }

    private Optional<Room> acceptedPriceRoom(User host) {
        return byName(demoRooms(host), DemoProtectionSeeder.LOFT);
    }

    private List<PriceAdjustment> adjustments(Room room) {
        return adjustmentRepository.findByRoomIdAndStayDateGreaterThanEqualOrderByStayDateAsc(room.getId(), LocalDate.now(clock));
    }

    private boolean isPriceEvent(PriceAdjustment price) {
        return price.getEventId() != null && eventRepository.findById(price.getEventId())
                .filter(event -> event.isDemo() && PRICE_EVENT.equals(event.getTitle())).isPresent();
    }

    // ---------------------------------------------------------------- is every scene ready?

    private List<Scene> scenes(User host, Map<String, User> demoUsers, List<Room> rooms, Optional<Event> concert, List<String> queued) {
        LocalDate today = LocalDate.now(clock);
        List<Scene> scenes = new ArrayList<>();
        long events = eventRepository.findActiveFrom(today).stream().filter(Event::isDemo)
                .filter(event -> DemoEventSeeder.DEMO_EVENTS.stream().anyMatch(spec -> spec.title().equals(event.getTitle()))).count();
        long approved = DemoEventSeeder.DEMO_EVENTS.stream()
                .filter(spec -> spec.status() == EventStatus.APPROVED).count();
        scenes.add(scene("events", events >= approved, null));
        boolean price = acceptedPriceRoom(host).map(room -> adjustments(room).stream()
                .anyMatch(item -> item.getStatus() == PriceAdjustmentStatus.ACCEPTED && isPriceEvent(item))).orElse(false);
        scenes.add(scene("price", price, null));
        scenes.add(scene("honesty", queued.isEmpty() && flagged(rooms, DemoProtectionSeeder.CASCADE_FLAT, HonestyAspect.NOISE), null));
        int stays = count("SELECT COUNT(*) FROM bookings WHERE booking_confirmation_code LIKE :code AND status = 'CONFIRMED' "
                + "AND user_id IN (:users) AND check_in_date > :today", new MapSqlParameterSource()
                .addValue("code", DemoProtectionSeeder.CODE_PREFIX + "%").addValue("today", today)
                .addValue("users", demoUsers.values().stream().map(User::getId).toList()));
        scenes.add(scene("protection", stays == 4, stays + "/4"));
        LocalDate start = today.plusDays(1);
        RoutePlan plan = routePlanner.plan(new RouteRequest(start, 3, 0, List.of(new RouteRequest.Leg("Yerevan", 2),
                new RouteRequest.Leg("Dilijan", 2), new RouteRequest.Leg("Sevan", 1)), null, null));
        boolean routeHouses = DemoRouteSeeder.NAMES.stream().allMatch(name -> byName(rooms, name).isPresent());
        scenes.add(scene("route", routeHouses && !plan.variants().isEmpty() && plan.missing().isEmpty(), start.toString()));
        scenes.add(scene("amenities", flagged(rooms, DemoAmenitySeeder.HEAT_DEMO, HonestyAspect.HEATING_COOLING), null));
        scenes.add(scene("trip", DemoTripSeeder.NAMES.stream().allMatch(name -> byName(rooms, name).isPresent()), null));
        scenes.add(scene("concierge", concert.isPresent() && flatsFree(rooms, concert.get().getStartsOn()),
                concert.map(event -> event.getStartsOn().toString()).orElse(null)));
        int favorites = Optional.ofNullable(demoUsers.get(DemoFavoritesSeeder.GUEST))
                .map(guest -> count("SELECT COUNT(*) FROM favorites WHERE user_id = :user",
                        new MapSqlParameterSource("user", guest.getId()))).orElse(0);
        scenes.add(scene("favorites", favorites >= 4, String.valueOf(favorites)));
        return scenes;
    }

    private static Scene scene(String id, boolean ready, String note) {
        return new Scene(id, ready, note);
    }

    /** Guests see this flag: the report is published. */
    private boolean flagged(List<Room> rooms, String name, HonestyAspect aspect) {
        return byName(rooms, name).map(room -> jdbc.queryForObject("SELECT COUNT(*) FROM listing_honesty_aspects a "
                        + "JOIN listing_honesty_reports r ON r.room_id = a.room_id AND r.status = 'PUBLISHED' "
                        + "WHERE a.room_id = ? AND a.aspect = ? AND a.guest_flag = TRUE", Integer.class, room.getId(), aspect.name()))
                .filter(Objects::nonNull).map(found -> found > 0).orElse(false);
    }

    /** All six flats exist and are free on the night of the concert. */
    private boolean flatsFree(List<Room> rooms, LocalDate night) {
        List<Long> flats = DemoConciergeSeeder.FLATS.stream().map(flat -> byName(rooms, flat.name()))
                .flatMap(Optional::stream).map(Room::getId).toList();
        return flats.size() == DemoConciergeSeeder.FLATS.size() && count("SELECT COUNT(*) FROM bookings WHERE room_id IN (:rooms) "
                + "AND status IN ('CONFIRMED', 'PENDING_PAYMENT') AND check_in_date <= :night AND check_out_date > :night",
                new MapSqlParameterSource().addValue("rooms", flats).addValue("night", night)) == 0;
    }

    private Optional<Event> concert() {
        LocalDate today = LocalDate.now(clock);
        return eventRepository.findActiveFrom(today).stream()
                .filter(event -> event.isDemo() && event.getTitle().startsWith(DemoConciergeSeeder.TITLE_PREFIX)
                        && event.getStartsOn().isAfter(today)).findFirst();
    }

    // ---------------------------------------------------------------- helpers

    /** is_demo alone is not enough: the listing must also belong to the seed host. */
    private List<Room> demoRooms(User host) {
        return roomRepository.findByDemoTrueOrderByIdAsc().stream()
                .filter(room -> room.getOwner() != null && room.getOwner().getId().equals(host.getId())).toList();
    }

    private static Optional<Room> byName(List<Room> rooms, String name) {
        return rooms.stream().filter(room -> name.equals(room.getHotelName())
                && room.getModerationStatus() == RoomModerationStatus.APPROVED).findFirst();
    }

    private int count(String query, MapSqlParameterSource parameters) {
        Integer found = sql.queryForObject(query, parameters, Integer.class);
        return found == null ? 0 : found;
    }
}
