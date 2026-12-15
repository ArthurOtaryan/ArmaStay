package com.armastay.honesty;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.dto.Response;
import com.armastay.entity.HonestyFlagOverride;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingClaim;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.MentionStance;
import com.armastay.entity.Review;
import com.armastay.entity.ReviewAspectMention;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.HonestyFlagOverrideRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.ReviewAspectMentionRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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

class HonestyReportServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 24);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private static final long ROOM = 9L;

    private final Map<Long, ListingHonestyReport> reports = new HashMap<>();
    private final List<HonestyFlagOverride> overrides = new ArrayList<>();
    private final List<ReviewAspectMention> mentions = new ArrayList<>();
    private final List<Review> reviews = new ArrayList<>();
    private final List<ListingClaim> claims = new ArrayList<>();

    private RoomRepository roomRepository;
    private ListingHonestyReportRepository reportRepository;
    private ListingClaimService claimService;
    private ReviewTaggingService taggingService;
    private EmailService emailService;
    private final HonestyProperties properties = new HonestyProperties();
    private final User host = user(1L);
    private final Room room = new Room();
    private long nextId = 1;

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        user.setEmail("u" + id + "@example.com");
        user.setFirstName("Host");
        return user;
    }

    @BeforeEach
    void setUp() {
        room.setId(ROOM);
        room.setOwner(host);
        room.setRoomDescription("Квартира на тихой улице, быстрый Wi-Fi.");
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        roomRepository = mock(RoomRepository.class);
        when(roomRepository.findById(ROOM)).thenReturn(Optional.of(room));
        when(roomRepository.findAllById(any())).thenReturn(List.of(room));

        reportRepository = mock(ListingHonestyReportRepository.class);
        when(reportRepository.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(reports.get((Long) i.getArgument(0))));
        when(reportRepository.save(any())).thenAnswer(i -> {
            ListingHonestyReport report = i.getArgument(0);
            reports.put(report.getRoomId(), report);
            return report;
        });
        when(reportRepository.findAll()).thenAnswer(i -> new ArrayList<>(reports.values()));
        when(reportRepository.findByStatusAndPublishAfterLessThanEqual(any(), any())).thenAnswer(i -> reports.values().stream()
                .filter(r -> r.getStatus() == i.getArgument(0) && r.getPublishAfter() != null && !r.getPublishAfter().isAfter(i.getArgument(1)))
                .toList());

        claimService = mock(ListingClaimService.class);
        when(claimService.claims(ROOM)).thenAnswer(i -> List.copyOf(claims));
        taggingService = mock(ReviewTaggingService.class);
        when(taggingService.tagRoom(anyLong(), anyLong())).thenReturn(new ReviewTaggingService.BatchResult(0, 0, 0, 0, Map.of()));
        emailService = mock(EmailService.class);

        claim(HonestyAspect.NOISE, "тихая улица", "на тихой улице");
        claim(HonestyAspect.WIFI, "быстрый Wi-Fi", "быстрый Wi-Fi");
        guests(HonestyAspect.WIFI, MentionStance.SUPPORTS, 3);
    }

    private HonestyReportService service(LocalDate today) {
        ReviewRepository reviewRepository = mock(ReviewRepository.class);
        when(reviewRepository.findByRoomId(ROOM)).thenAnswer(i -> List.copyOf(reviews));
        ReviewAspectMentionRepository mentionRepository = mock(ReviewAspectMentionRepository.class);
        when(mentionRepository.findByRoomId(ROOM)).thenAnswer(i -> List.copyOf(mentions));
        HonestyFlagOverrideRepository overrideRepository = mock(HonestyFlagOverrideRepository.class);
        when(overrideRepository.findByRoomIdOrderByCreatedAtDesc(ROOM)).thenAnswer(i -> List.copyOf(overrides));
        when(overrideRepository.save(any())).thenAnswer(i -> {
            overrides.add(i.getArgument(0));
            return i.getArgument(0);
        });
        return new HonestyReportService(roomRepository, reviewRepository, mentionRepository, overrideRepository, reportRepository,
                claimService, taggingService, new HonestyAggregator(properties), properties, emailService,
                new ObjectMapper().findAndRegisterModules(), new ReviewAspectTaggerTest.NoOpTransactions(),
                Clock.fixed(today.atStartOfDay(ZONE).toInstant(), ZONE), true);
    }

    private void claim(HonestyAspect aspect, String text, String quote) {
        ListingClaim claim = new ListingClaim();
        claim.setRoomId(ROOM);
        claim.setAspect(aspect);
        claim.setClaimText(text);
        claim.setSourceQuote(quote);
        claims.add(claim);
    }

    private void guests(HonestyAspect aspect, MentionStance stance, int count) {
        for (int i = 0; i < count; i++) {
            Review review = new Review();
            review.setId(nextId++);
            review.setCreatedAt(TODAY.minusDays(5).atStartOfDay());
            reviews.add(review);
            ReviewAspectMention mention = new ReviewAspectMention();
            mention.setReviewId(review.getId());
            mention.setRoomId(ROOM);
            mention.setAspect(aspect);
            mention.setStance(stance);
            mention.setQuote(aspect + " " + stance + " #" + review.getId());
            mentions.add(mention);
        }
    }

    @Test
    void newFlagIsADraftForTheHostThenPublishedAfterTheGracePeriod() {
        guests(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 3);
        HonestyReportService service = service(TODAY);

        service.recompute(ROOM, 0).orElseThrow();

        ListingHonestyReport report = reports.get(ROOM);
        assertEquals(HonestyReportStatus.DRAFT_FOR_HOST, report.getStatus());
        assertEquals(TODAY.plusDays(14), report.getPublishAfter());
        verify(emailService).sendHonestyDraftNotice(eq(host), eq(room), eq(List.of("Тишина / шум")), eq(TODAY.plusDays(14)));
        assertTrue(service.guestView(ROOM, "ru").isEmpty(), "guests never see a draft");

        @SuppressWarnings("unchecked")
        Map<String, Object> hostData = (Map<String, Object>) service.hostView(host, ROOM, "ru").getData();
        assertEquals("DRAFT_FOR_HOST", hostData.get("status"));
        assertEquals(14L, hostData.get("daysUntilPublic"));
        assertEquals(403, service.hostView(user(2L), ROOM, "ru").getStatusCode(), "another host");

        assertEquals(0, service(TODAY.plusDays(13)).publishDue());
        assertEquals(1, service(TODAY.plusDays(14)).publishDue());

        Map<String, Object> guest = service.guestView(ROOM, "ru").orElseThrow();
        assertEquals(List.of("Wi-Fi"), guest.get("confirmed"));
        @SuppressWarnings("unchecked")
        Map<String, Object> flag = ((List<Map<String, Object>>) guest.get("contradicted")).get(0);
        assertEquals("В описании: «на тихой улице». 3 из 3 гостей пишут иначе.", flag.get("text"));
        assertEquals(2, ((List<?>) flag.get("quotes")).size());
        assertEquals(50, guest.get("honestyIndex"));

        room.setModerationStatus(RoomModerationStatus.PENDING);
        assertTrue(service.guestView(ROOM, "ru").isEmpty(), "a listing back in moderation shows guests nothing, like its page");
        assertTrue(service.guestView(999L, "ru").isEmpty(), "unknown listing");
    }

    @Test
    void withoutFlagsTheReportIsPublishedAtOnceAndNoMailIsSent() {
        guests(HonestyAspect.NOISE, MentionStance.SUPPORTS, 2);

        service(TODAY).recompute(ROOM, 0);

        assertEquals(HonestyReportStatus.PUBLISHED, reports.get(ROOM).getStatus());
        assertEquals(List.of("Тишина / шум", "Wi-Fi"), service(TODAY).guestView(ROOM, "ru").orElseThrow().get("confirmed"));
        verify(emailService, never()).sendHonestyDraftNotice(any(), any(), any(), any());
    }

    @Test
    void aPublishedFlagStaysPublishedButANewFlagStartsANewGracePeriod() {
        guests(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 3);
        service(TODAY).recompute(ROOM, 0);
        service(TODAY.plusDays(14)).publishDue();

        service(TODAY.plusDays(20)).recompute(ROOM, 0);
        assertEquals(HonestyReportStatus.PUBLISHED, reports.get(ROOM).getStatus(), "same flag: no new draft");
        verify(emailService, times(1)).sendHonestyDraftNotice(any(), any(), any(), any());

        guests(HonestyAspect.WIFI, MentionStance.CONTRADICTS, 6);
        service(TODAY.plusDays(21)).recompute(ROOM, 0);
        assertEquals(HonestyReportStatus.DRAFT_FOR_HOST, reports.get(ROOM).getStatus(), "Wi-Fi is a new flag");
        assertEquals(TODAY.plusDays(35), reports.get(ROOM).getPublishAfter());
        verify(emailService, times(2)).sendHonestyDraftNotice(any(), any(), any(), any());
    }

    @Test
    void zeroGraceDaysPublishesAFlagImmediately() {
        properties.setHostGraceDays(0);
        guests(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 3);

        service(TODAY).recompute(ROOM, 0);

        assertEquals(HonestyReportStatus.PUBLISHED, reports.get(ROOM).getStatus());
        assertTrue(service(TODAY).guestView(ROOM, "en").isPresent());
    }

    @Test
    void notApprovedListingsAndADescriptionKnownToHaveNoPromisesAreNotReadAgain() {
        room.setModerationStatus(RoomModerationStatus.PENDING);
        assertTrue(service(TODAY).recompute(ROOM, 0).isEmpty());
        verify(claimService, never()).refresh(anyLong(), any());

        room.setModerationStatus(RoomModerationStatus.APPROVED);
        claims.clear();
        service(TODAY).recompute(ROOM, 0);
        service(TODAY).recompute(ROOM, 0);
        verify(claimService, times(1)).refresh(ROOM, room.getRoomDescription());
        assertTrue(service(TODAY).guestView(ROOM, "ru").isEmpty(), "no promises: nothing to show");
    }

    @Test
    void hostReplyIsValidatedAndShownWithTheFlag() {
        properties.setHostGraceDays(0);
        guests(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 3);
        HonestyReportService service = service(TODAY);
        service.recompute(ROOM, 0);

        assertEquals(400, service.hostReply(host, ROOM, "NOISE", "See https://example.com").getStatusCode());
        assertEquals(400, service.hostReply(host, ROOM, "NOISE", "x".repeat(301)).getStatusCode());
        assertEquals(400, service.hostReply(host, ROOM, "PARKING", "We have parking").getStatusCode(), "not promised");
        assertEquals(403, service.hostReply(user(2L), ROOM, "NOISE", "Not mine").getStatusCode());
        Response ok = service.hostReply(host, ROOM, "noise", "  Мы поставили новые окна  в мае. ");
        assertEquals(200, ok.getStatusCode());

        @SuppressWarnings("unchecked")
        Map<String, Object> flag = ((List<Map<String, Object>>) service.guestView(ROOM, "ru").orElseThrow().get("contradicted")).get(0);
        assertEquals("Мы поставили новые окна в мае.", flag.get("hostReply"));
    }

    @Test
    void adminRemovesAHostReplyAndTheFlagStays() {
        properties.setHostGraceDays(0);
        guests(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 3);
        HonestyReportService service = service(TODAY);
        service.recompute(ROOM, 0);
        assertEquals(200, service.hostReply(host, ROOM, "NOISE", "Rude words here").getStatusCode());

        assertEquals(400, service.removeReply(5L, ROOM, "POOL").getStatusCode());
        assertEquals(404, service.removeReply(5L, 999L, "NOISE").getStatusCode());
        assertEquals(200, service.removeReply(5L, ROOM, "NOISE").getStatusCode());

        @SuppressWarnings("unchecked")
        Map<String, Object> flag = ((List<Map<String, Object>>) service.guestView(ROOM, "ru").orElseThrow().get("contradicted")).get(0);
        assertNull(flag.get("hostReply"), "the reply is hidden; the flag itself is not touched");
        assertEquals(200, service.hostReply(host, ROOM, "NOISE", "New windows since May").getStatusCode(), "the host may reply again");
    }

    @Test
    void adminDismissalNeedsAReasonAndHidesTheFlagFromGuests() {
        properties.setHostGraceDays(0);
        guests(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 3);
        HonestyReportService service = service(TODAY);
        service.recompute(ROOM, 0);

        assertEquals(400, service.dismiss(5L, ROOM, "NOISE", " ").getStatusCode());
        assertEquals(400, service.dismiss(5L, ROOM, "POOL", "x").getStatusCode());
        assertEquals(200, service.dismiss(5L, ROOM, "NOISE", "The bar closed in October").getStatusCode());

        Map<String, Object> guest = service.guestView(ROOM, "ru").orElseThrow();
        assertTrue(((List<?>) guest.get("contradicted")).isEmpty());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) service.adminList(null, "en").getData();
        assertTrue((Boolean) rows.get(0).get("hasFlags"), "the admin still sees the computed status");
        assertEquals(400, service.adminList("NOPE", "en").getStatusCode());
    }

    @Test
    void warningTemplatesInThreeLanguagesAndReplyCleaning() {
        HonestyAggregator.ClaimResult claim = new HonestyAggregator.ClaimResult(HonestyAspect.NOISE, "quiet", "quiet street",
                ClaimStatus.CONTRADICTED, 1, 3, 1, 3, List.of(), false, true, null);

        assertEquals("The description says: “quiet street”. 3 of 4 guests say otherwise.", HonestyReportService.warning(claim, "en"));
        assertTrue(HonestyReportService.warning(claim, "hy").contains("4 հյուրից 3-ը"));
        assertTrue(HonestyReportService.cleanReply("write to me at host@mail.am").isEmpty());
        assertTrue(HonestyReportService.cleanReply("<script>x</script>").isEmpty());
        assertFalse(HonestyReportService.cleanReply("Окна заменили в 2026 году").isEmpty());
    }

    @Test
    void featureOffDoesNothing() {
        HonestyReportService off = new HonestyReportService(roomRepository, mock(ReviewRepository.class), mock(ReviewAspectMentionRepository.class),
                mock(HonestyFlagOverrideRepository.class), reportRepository, claimService, taggingService, new HonestyAggregator(properties),
                properties, emailService, new ObjectMapper(), new ReviewAspectTaggerTest.NoOpTransactions(), Clock.systemDefaultZone(), false);

        assertTrue(off.recompute(ROOM, 0).isEmpty());
        verify(taggingService, never()).tagRoom(anyLong(), anyLong());
        verify(emailService, never()).sendHonestyDraftNotice(any(), any(), any(), any());
        assertTrue(reports.isEmpty());
        assertEquals(LocalDateTime.class, LocalDateTime.now().getClass(), "sanity");
        verify(claimService, never()).refresh(anyLong(), anyString());
    }
}
