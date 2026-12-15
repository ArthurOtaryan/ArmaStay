package com.armastay.config.seed;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.CancellationPolicy;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.RoomModerationStatus;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic demo data for the {@code dev} profile. Not a Flyway migration.
 *
 * <p>Listings come from {@code seed/catalog.json}, built by {@code backend/scripts/seed/build_catalog.py}:
 * 50 real hotels of Armenia from OpenStreetMap (65 rooms; invented prices, no invented reviews), 48 invented houses
 * and 2 houses of the demo host in real towns, each with 3-5 free-licensed Wikimedia Commons photos (authors and
 * licenses in {@code docs/seed-photo-credits.md}).
 * Users, bookings and reviews are generated here; every review has an earlier confirmed stay behind it.
 */
public final class DevSeedPlan {

    public static final String MARKER_EMAIL = "seed.user01@armastay.local";
    public static final String HOST_EMAIL = "seed.host01@armastay.local";
    public static final String SHARED_PASSWORD = "Test1234!";
    public static final int USER_COUNT = 19;
    public static final int LISTING_COUNT = 115;
    public static final int HOTEL_COUNT = 50;
    public static final int HOTEL_ROOM_COUNT = 65;
    public static final int HOUSE_COUNT = 50;
    public static final int HOST_LISTING_COUNT = 2;
    public static final int MIN_PHOTOS_PER_LISTING = 3;
    public static final int MAX_PHOTOS_PER_LISTING = 5;
    private static final String CATALOG = "/seed/catalog.json";

    private static final String[] FIRST_NAMES = {
            "Ani", "Arman", "Lilit", "Narek", "Sona", "Tigran", "Mariam", "Gor",
            "Tatev", "Hayk", "Nune", "Vardan", "Siranush", "Karen", "Arpine", "Davit"
    };
    private static final String[] LAST_NAMES = {
            "Petrosyan", "Hakobyan", "Sargsyan", "Grigoryan", "Karapetyan",
            "Avetisyan", "Davtyan", "Hovhannisyan", "Melkonyan", "Ghazaryan"
    };
    private static final String[] GOOD_COMMENTS = {
            "Очень чисто и уютно, хозяева встретили как родных. Обязательно вернёмся.",
            "Отличное расположение, всё рядом. Завтрак вкусный, персонал приветливый.",
            "Great stay: quiet, comfortable bed and a lovely view in the morning.",
            "Всё как на фото, даже лучше. Рекомендую для семейного отдыха.",
            "Friendly hosts, spotless place and easy check-in. Would book again.",
            "Տեղը շատ հարմար է, մաքուր և հանգիստ։ Անպայման կվերադառնանք։",
            "Тихо, тепло и красиво. Удобно добираться до достопримечательностей.",
    };
    private static final String[] MIXED_COMMENTS = {
            "Неплохо за свои деньги, но вечером было шумно.",
            "Good location, although the bathroom could use an update.",
            "Нормально, но Wi-Fi работал с перебоями.",
            "Comfortable enough for a short stay; breakfast was average.",
    };
    private static final String[] WEAK_COMMENTS = {
            "Фото выглядели лучше, чем в реальности. Было прохладно ночью.",
            "Check-in took a long time and the room was not quite ready.",
            "Слабая звукоизоляция и старая мебель. На одну ночь пойдёт.",
    };

    private static List<RoomSpec> rooms;

    private DevSeedPlan() {
    }

    public static List<UserSpec> users() {
        List<UserSpec> users = new ArrayList<>();
        users.add(new UserSpec("seed.admin01@armastay.local", "Seed", "AdminOne", "ADMIN", "91000001"));
        users.add(new UserSpec("seed.admin02@armastay.local", "Seed", "AdminTwo", "ADMIN", "91000002"));
        int guestCount = USER_COUNT - 3;
        for (int i = 1; i <= guestCount; i++) {
            String email = "seed.user%02d@armastay.local".formatted(i);
            String first = FIRST_NAMES[(i - 1) % FIRST_NAMES.length];
            String last = LAST_NAMES[(i - 1) % LAST_NAMES.length];
            users.add(new UserSpec(email, first, last, "USER", String.valueOf(91000010 + i)));
        }
        users.add(new UserSpec(HOST_EMAIL, "Arman", "Hostyan", "LANDLORD", "91000999"));
        return users;
    }

    /** Index of seed.user01 in {@link #users()}. */
    public static int guestUserIndex() {
        return 2;
    }

    /** False until build_catalog.py has produced seed/catalog.json. */
    public static boolean catalogAvailable() {
        return DevSeedPlan.class.getResource(CATALOG) != null;
    }

    /** All listings in catalog order; the two host houses are last. */
    public static List<RoomSpec> rooms() {
        if (rooms == null) {
            rooms = List.copyOf(readCatalog());
        }
        return rooms;
    }

    public static int hostApprovedRoomIndex() {
        List<RoomSpec> all = rooms();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).ownerEmail() != null && all.get(i).moderationStatus() == RoomModerationStatus.APPROVED) {
                return i;
            }
        }
        throw new IllegalStateException("catalog.json has no approved host house");
    }

    /**
     * Past stays behind every review, some future stays so calendars show busy nights, the README's
     * Yerevan Deluxe stay on 10-15 October, one cancelled stay and the host's incoming booking.
     */
    public static List<BookingSpec> bookings(LocalDate today) {
        List<RoomSpec> listings = rooms();
        List<Integer> guests = guestIndexes();
        List<BookingSpec> bookings = new ArrayList<>();

        for (int room = 0; room < listings.size(); room++) {
            RoomSpec listing = listings.get(room);
            List<Integer> scores = listing.reviewScores();
            for (int k = 0; k < scores.size(); k++) {
                LocalDate checkOut = today.minusDays(14L + room % 30 + 10L * k);
                LocalDate checkIn = checkOut.minusDays(2 + (room + k) % 3);
                bookings.add(booking(room, reviewer(guests, room, k), checkIn, checkOut, listing, bookings.size(),
                        BookingStatus.CONFIRMED, null));
            }
            if (room % 3 == 0 && listing.ownerEmail() == null) {
                LocalDate checkIn = today.plusDays(10L + room % 45);
                bookings.add(booking(room, guests.get((room * 5 + 1) % guests.size()), checkIn, checkIn.plusDays(3),
                        listing, bookings.size(), BookingStatus.CONFIRMED, null));
            }
        }

        int yerevanDeluxe = firstYerevanDeluxeUnder200();
        LocalDate octoberIn = octoberRangeStart(today);
        bookings.add(booking(yerevanDeluxe, guestUserIndex(), octoberIn, octoberIn.plusDays(5),
                listings.get(yerevanDeluxe), bookings.size(), BookingStatus.CONFIRMED, null));
        bookings.add(booking(yerevanDeluxe, guestUserIndex() + 1, today.minusDays(11), today.minusDays(8),
                listings.get(yerevanDeluxe), bookings.size(), BookingStatus.CANCELLED, null));

        int host = hostApprovedRoomIndex();
        LocalDate hostIn = octoberIn.plusDays(21);
        bookings.add(booking(host, guestUserIndex(), hostIn, hostIn.plusDays(3), listings.get(host),
                bookings.size(), BookingStatus.CONFIRMED, "SEED-HOST-INCOMING"));
        return bookings;
    }

    /** One review per scored stay, written by the guest of that stay. */
    public static List<ReviewSpec> reviews(LocalDate today) {
        List<RoomSpec> listings = rooms();
        List<Integer> guests = guestIndexes();
        List<ReviewSpec> reviews = new ArrayList<>();
        for (int room = 0; room < listings.size(); room++) {
            List<Integer> scores = listings.get(room).reviewScores();
            for (int k = 0; k < scores.size(); k++) {
                int score = scores.get(k);
                reviews.add(new ReviewSpec(room, reviewer(guests, room, k), score, comment(score, room + k)));
            }
        }
        return reviews;
    }

    public static LocalDate octoberRangeStart(LocalDate today) {
        LocalDate candidate = LocalDate.of(today.getYear(), 10, 10);
        return candidate.plusDays(5).isBefore(today) ? candidate.plusYears(1) : candidate;
    }

    public static int firstYerevanDeluxeUnder200() {
        List<RoomSpec> listings = rooms();
        for (int i = 0; i < listings.size(); i++) {
            RoomSpec room = listings.get(i);
            if ("Yerevan".equals(room.city()) && "Deluxe".equals(room.roomType())
                    && room.price().compareTo(new BigDecimal("200.00")) < 0) {
                return i;
            }
        }
        throw new IllegalStateException("catalog.json needs a Yerevan Deluxe under 200 USD");
    }

    /** Distinct guests per listing (k < guest count), so a guest reviews a listing at most once. */
    private static int reviewer(List<Integer> guests, int room, int k) {
        return guests.get((room * 3 + k) % guests.size());
    }

    private static String comment(int score, int variant) {
        String[] pool = score >= 4 ? GOOD_COMMENTS : score == 3 ? MIXED_COMMENTS : WEAK_COMMENTS;
        return pool[variant % pool.length];
    }

    private static List<Integer> guestIndexes() {
        List<UserSpec> users = users();
        List<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < users.size(); i++) {
            if ("USER".equals(users.get(i).role())) {
                indexes.add(i);
            }
        }
        return indexes;
    }

    private static BookingSpec booking(int room, int user, LocalDate checkIn, LocalDate checkOut, RoomSpec listing,
                                       int number, BookingStatus status, String code) {
        long nights = Math.max(1, ChronoUnit.DAYS.between(checkIn, checkOut));
        int adults = Math.min(listing.maxAdults(), 1 + room % 2);
        int children = listing.maxChildren() > 0 && room % 4 == 0 ? 1 : 0;
        BigDecimal total = listing.price().multiply(BigDecimal.valueOf(nights)).setScale(2, RoundingMode.HALF_UP);
        return new BookingSpec(room, user, checkIn, checkOut, adults, children, adults + children,
                code != null ? code : "SEED-%06d".formatted(number + 1), total, BigDecimal.ZERO, status);
    }

    private static List<RoomSpec> readCatalog() {
        try (InputStream in = DevSeedPlan.class.getResourceAsStream(CATALOG)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + CATALOG + ". Run backend/scripts/seed/build_catalog.py");
            }
            ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
            CatalogFile file = mapper.readValue(in, CatalogFile.class);
            List<RoomSpec> specs = new ArrayList<>();
            for (CatalogListing listing : file.listings()) {
                specs.add(listing.toSpec());
            }
            return specs;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read " + CATALOG, exception);
        }
    }

    record CatalogFile(List<CatalogListing> listings) {
    }

    record CatalogListing(
            String kind, String name, String roomType, String city, String address, double lat, double lon,
            int apartmentRooms, String price, int maxAdults, int maxChildren, Integer minNights,
            String cancellationPolicy, String securityDeposit, String description, String owner,
            String moderation, List<PhotoSpec> photos, List<Integer> reviewScores
    ) {
        RoomSpec toSpec() {
            return new RoomSpec(
                    city, roomType, apartmentRooms, new BigDecimal(price), photos, description, address, lat, lon,
                    maxAdults, maxChildren, maxAdults + maxChildren, name, PropertyKind.valueOf(kind),
                    minNights, cancellationPolicy == null ? null : CancellationPolicy.valueOf(cancellationPolicy),
                    securityDeposit == null ? null : new BigDecimal(securityDeposit),
                    "host".equals(owner) ? HOST_EMAIL : null, RoomModerationStatus.valueOf(moderation),
                    reviewScores == null ? List.of() : List.copyOf(reviewScores));
        }
    }

    /** Wikimedia Commons photo with its credit line. */
    public record PhotoSpec(String url, String author, String license, String source) {
    }

    public record UserSpec(String email, String firstName, String lastName, String role, String phoneNumber) {
    }

    public record RoomSpec(
            String city,
            String roomType,
            int apartmentRooms,
            BigDecimal price,
            List<PhotoSpec> photos,
            String description,
            String address,
            double latitude,
            double longitude,
            int maxAdults,
            int maxChildren,
            int maxCapacity,
            String hotelName,
            PropertyKind propertyKind,
            Integer minNights,
            CancellationPolicy cancellationPolicy,
            BigDecimal securityDeposit,
            String ownerEmail,
            RoomModerationStatus moderationStatus,
            List<Integer> reviewScores
    ) {
    }

    public record BookingSpec(
            int roomIndex,
            int userIndex,
            LocalDate checkIn,
            LocalDate checkOut,
            int numOfAdults,
            int numOfChildren,
            int totalGuests,
            String confirmationCode,
            BigDecimal totalPrice,
            BigDecimal discount,
            BookingStatus status
    ) {
    }

    public record ReviewSpec(int roomIndex, int userIndex, int rating, String comment) {
    }
}
