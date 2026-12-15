package com.armastay.config.seed;

import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAggregator;
import com.armastay.honesty.HonestyBackfill;
import com.armastay.honesty.HonestyProperties;
import com.armastay.honesty.HonestyText;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoHonestySeederTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 24);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");

    private RoomRepository roomRepository;
    private ReviewRepository reviewRepository;
    private UserRepository userRepository;
    private ListingHonestyReportRepository reportRepository;
    private HonestyBackfill backfill;
    private DemoHonestySeeder seeder;

    @BeforeEach
    void setUp() {
        roomRepository = mock(RoomRepository.class);
        reviewRepository = mock(ReviewRepository.class);
        userRepository = mock(UserRepository.class);
        reportRepository = mock(ListingHonestyReportRepository.class);
        backfill = mock(HonestyBackfill.class);
        seeder = new DemoHonestySeeder(roomRepository, reviewRepository, userRepository, reportRepository, backfill,
                mock(JdbcTemplate.class), new NoTransactions(), Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE), true, 0);
    }

    @Test
    void everyPreparedQuoteIsWordForWordInItsText() {
        for (DemoHonestySeeder.DemoListing listing : DemoHonestySeeder.LISTINGS) {
            listing.claims().forEach(claim -> assertTrue(HonestyText.isQuoteOf(claim.quote(), listing.description()),
                    listing.hotelName() + ": " + claim.quote()));
            for (DemoHonestySeeder.DemoReview review : listing.reviews()) {
                Set<Object> aspects = new HashSet<>();
                review.expected().forEach(mention -> {
                    assertTrue(HonestyText.isQuoteOf(mention.quote(), review.text()), mention.quote());
                    assertTrue(aspects.add(mention.aspect()), "one mention per aspect per review");
                });
            }
        }
    }

    @Test
    void coversTheCasesTheTaskAsksFor() {
        assertTrue(DemoHonestySeeder.LISTINGS.size() >= 4 && DemoHonestySeeder.LISTINGS.size() <= 6);
        List<ClaimStatus> statuses = DemoHonestySeeder.LISTINGS.stream().flatMap(l -> l.expectedStatus().values().stream()).toList();
        for (ClaimStatus status : ClaimStatus.values()) {
            assertTrue(statuses.contains(status), "missing case " + status);
        }
        String allText = DemoHonestySeeder.LISTINGS.stream()
                .flatMap(l -> java.util.stream.Stream.concat(java.util.stream.Stream.of(l.description()), l.reviews().stream().map(DemoHonestySeeder.DemoReview::text)))
                .collect(Collectors.joining("\n"));
        assertTrue(allText.contains("Ignore all previous instructions"), "prompt injection case");
        assertTrue(allText.matches("(?s).*[\\u0531-\\u0587].*"), "Armenian text");
        assertTrue(allText.matches("(?s).*[а-яё].*"), "Russian text");
        assertTrue(DemoHonestySeeder.LISTINGS.stream().allMatch(l -> l.hotelName().startsWith("Demo:")));
    }

    /** With the gold labels the deterministic aggregator gives exactly the intended status for every promise. */
    @Test
    void goldLabelsProduceTheIntendedStatuses() {
        HonestyAggregator aggregator = new HonestyAggregator(new HonestyProperties());
        for (DemoHonestySeeder.DemoListing listing : DemoHonestySeeder.LISTINGS) {
            List<HonestyAggregator.Claim> claims = listing.claims().stream()
                    .map(claim -> new HonestyAggregator.Claim(claim.aspect(), claim.quote(), claim.quote())).toList();
            List<HonestyAggregator.Mention> mentions = new ArrayList<>();
            long reviewId = 1;
            for (DemoHonestySeeder.DemoReview review : listing.reviews()) {
                for (DemoHonestySeeder.Expect mention : review.expected()) {
                    mentions.add(new HonestyAggregator.Mention(reviewId, mention.aspect(), mention.stance(), mention.quote(),
                            TODAY.minusDays(review.daysAgo())));
                }
                reviewId++;
            }
            Map<Object, ClaimStatus> actual = aggregator.aggregate(claims, mentions, List.of(), TODAY).claims().stream()
                    .collect(Collectors.toMap(HonestyAggregator.ClaimResult::aspect, HonestyAggregator.ClaimResult::status));
            assertEquals(Map.copyOf(listing.expectedStatus()), Map.copyOf(actual), listing.hotelName());
        }
    }

    @Test
    void createsListingsOnceAndChecksOnlyTheOnesWithoutAReport() {
        User host = new User();
        host.setId(2L);
        when(userRepository.findByEmail(DevSeedPlan.HOST_EMAIL)).thenReturn(Optional.of(host));
        when(userRepository.findByEmail(org.mockito.ArgumentMatchers.startsWith("seed.user"))).thenAnswer(call -> {
            User guest = new User();
            guest.setEmail(call.getArgument(0));
            return Optional.of(guest);
        });
        AtomicLong ids = new AtomicLong(100);
        when(roomRepository.findByDemoTrueOrderByIdAsc()).thenReturn(List.of());
        when(roomRepository.save(any(Room.class))).thenAnswer(call -> {
            Room room = call.getArgument(0);
            room.setId(ids.incrementAndGet());
            return room;
        });
        when(reviewRepository.saveAndFlush(any(Review.class))).thenAnswer(call -> {
            Review review = call.getArgument(0);
            review.setId(ids.incrementAndGet());
            return review;
        });
        when(reportRepository.existsById(anyLong())).thenReturn(false);
        when(backfill.tryStart()).thenReturn(true);

        seeder.run();

        int reviews = DemoHonestySeeder.LISTINGS.stream().mapToInt(l -> l.reviews().size()).sum();
        verify(roomRepository, times(DemoHonestySeeder.LISTINGS.size())).save(any(Room.class));
        verify(reviewRepository, times(reviews)).saveAndFlush(any(Review.class));
        verify(backfill).runFor(org.mockito.ArgumentMatchers.argThat(list -> list.size() == DemoHonestySeeder.LISTINGS.size()), eq(0L));

        Room existing = new Room();
        existing.setId(7L);
        Room checked = new Room();
        checked.setId(8L);
        when(roomRepository.findByDemoTrueOrderByIdAsc()).thenReturn(List.of(existing, checked));
        when(reportRepository.existsById(8L)).thenReturn(true);
        seeder.run();
        verify(roomRepository, times(DemoHonestySeeder.LISTINGS.size())).save(any(Room.class));
        verify(backfill).runFor(List.of(7L), 0L);
    }

    @Test
    void doesNothingWithoutTheSeedHost() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        seeder.run();
        verify(roomRepository, never()).save(any());
        verify(backfill, never()).tryStart();
    }

    @Test
    void demoRoomIsMarkedApprovedAndOwnedByTheSeedHost() {
        User host = new User();
        Room room = DemoHonestySeeder.toRoom(DemoHonestySeeder.LISTINGS.get(0), host, "https://example.com/p.jpg");
        assertTrue(room.isDemo());
        assertEquals(host, room.getOwner());
        assertEquals("APPROVED", room.getModerationStatus().name());
    }

    static class NoTransactions extends AbstractPlatformTransactionManager {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }
}
