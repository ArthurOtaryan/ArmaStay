package com.armastay.db;

import com.armastay.entity.Booking;
import com.armastay.entity.Event;
import com.armastay.entity.EventProtectionCase;
import com.armastay.entity.EventStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.ProtectionCaseKind;
import com.armastay.entity.ProtectionCaseStatus;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.EventProtectionCaseRepository;
import com.armastay.repository.EventRepository;
import com.armastay.service.interfaces.IEventService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** EVP-1: migration V33 on MySQL — new event statuses and audit, protection flags, the cases table and its checks. */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class EventProtectionDbTest extends MySqlDbTestBase {

    @Autowired
    private IEventService eventService;

    @Autowired
    private EventRepository events;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private EventProtectionCaseRepository cases;

    @Autowired
    private JdbcTemplate jdbc;

    private Event approved(String title, LocalDate starts) {
        Event event = new Event();
        event.setTitle(title);
        event.setTitleNormalized(title.toLowerCase());
        event.setCategory(com.armastay.entity.EventCategory.CONCERT);
        event.setStartsOn(starts);
        event.setEndsOn(starts);
        event.setCity("Yerevan");
        event.setSourceName("test-source");
        event.setStatus(EventStatus.APPROVED);
        return events.save(event);
    }

    private Booking booking(Room room, User guest, Long eventId, boolean protectedFlag) {
        Booking booking = new Booking();
        booking.setRoom(room);
        booking.setUser(guest);
        booking.setCheckInDate(LocalDate.now().plusDays(20));
        booking.setCheckOutDate(LocalDate.now().plusDays(22));
        booking.setNumOfAdults(2);
        booking.setTotalNumOfGuest(2);
        booking.setTotalPrice(new java.math.BigDecimal("200.00"));
        booking.setBookingConfirmationCode("EVP" + System.nanoTime() % 1_000_000_000);
        booking.setLinkedEventId(eventId);
        booking.setEventProtected(protectedFlag);
        return bookings.save(booking);
    }

    @Test
    void cancelAndRescheduleAreStoredWithWhoWhenAndWhy() {
        User admin = guest("evp-admin");
        Event concert = approved("EVP Rock Night", LocalDate.now().plusDays(20));
        Event festival = approved("EVP Wine Days", LocalDate.now().plusDays(30));

        assertEquals(200, eventService.cancelEvent(concert.getId(), admin.getId(), "Artist ill").getStatusCode());
        Event cancelled = events.findById(concert.getId()).orElseThrow();
        assertEquals(EventStatus.CANCELLED, cancelled.getStatus());
        assertEquals(admin.getId(), cancelled.getStatusChangedBy());
        assertEquals("Artist ill", cancelled.getStatusReason());
        assertNotNull(cancelled.getStatusChangedAt());
        assertFalse(events.findActiveFrom(LocalDate.now()).stream().anyMatch(e -> e.getId().equals(concert.getId())),
                "cancelled events are not shown to guests");

        LocalDate newStart = LocalDate.now().plusDays(40);
        assertEquals(200, eventService.rescheduleEvent(festival.getId(), admin.getId(), newStart, newStart.plusDays(1), "Weather").getStatusCode());
        Event moved = events.findById(festival.getId()).orElseThrow();
        assertEquals(EventStatus.RESCHEDULED, moved.getStatus());
        assertEquals(newStart, moved.getStartsOn());
        assertEquals(LocalDate.now().plusDays(30), moved.getOriginalStartsOn());
        assertTrue(events.findActiveFrom(LocalDate.now()).stream().anyMatch(e -> e.getId().equals(festival.getId())),
                "rescheduled events stay visible with their new dates");
    }

    @Test
    void bookingKeepsItsEventAndProtectionSnapshotAndTheEventDeletionClearsTheLink() {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "80", 40.18, 44.51);
        room.setEventProtection(true);
        room = roomRepository.save(room);
        assertTrue(roomRepository.findById(room.getId()).orElseThrow().isEventProtection());

        Event concert = approved("EVP Jazz Hall", LocalDate.now().plusDays(21));
        Booking stored = booking(room, guest("evp-guest"), concert.getId(), true);
        Booking reread = bookings.findById(stored.getId()).orElseThrow();
        assertEquals(concert.getId(), reread.getLinkedEventId());
        assertTrue(reread.isEventProtected());

        jdbc.update("DELETE FROM events WHERE id = ?", concert.getId());
        assertNull(jdbc.queryForObject("SELECT linked_event_id FROM bookings WHERE id = ?", Long.class, stored.getId()),
                "ON DELETE SET NULL");
    }

    @Test
    void oneCasePerBookingAndTheDatabaseRejectsUnknownValues() {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "90", 40.18, 44.51);
        Event concert = approved("EVP Opera Gala", LocalDate.now().plusDays(25));
        Booking booking = booking(room, guest("evp-case"), concert.getId(), true);

        EventProtectionCase first = new EventProtectionCase();
        first.setBookingId(booking.getId());
        first.setEventId(concert.getId());
        first.setKind(ProtectionCaseKind.CANCELLED);
        first.setOfferedOptions("[\"REFUND\",\"KEEP\"]");
        first.setDecideBy(LocalDate.now().plusDays(7));
        cases.save(first);
        assertEquals(ProtectionCaseStatus.OFFERED, cases.findByBookingId(booking.getId()).orElseThrow().getStatus());

        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO event_protection_cases (booking_id, event_id, kind, offered_options, decide_by) VALUES (?, ?, 'CANCELLED', '[]', CURDATE())",
                booking.getId(), concert.getId()), "one case per booking");
        Booking other = booking(room, guest("evp-case2"), concert.getId(), true);
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO event_protection_cases (booking_id, event_id, kind, offered_options, decide_by) VALUES (?, ?, 'POSTPONED', '[]', CURDATE())",
                other.getId(), concert.getId()));
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO event_protection_cases (booking_id, event_id, kind, offered_options, decide_by, status) VALUES (?, ?, 'CANCELLED', '[]', CURDATE(), 'DONE')",
                other.getId(), concert.getId()));
        assertThrows(Exception.class, () -> jdbc.update("UPDATE events SET status = 'POSTPONED' WHERE id = ?", concert.getId()));
    }

    @Autowired
    private com.armastay.service.interfaces.IBookingService bookingService;

    @Test
    void bookingServiceStoresAValidLinkAndRefusesAWrongOne() {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "70", 40.1811, 44.5136);
        room.setEventProtection(true);
        room.setMinNights(1);
        room = roomRepository.save(room);
        User guest = guest("evp-link");
        LocalDate start = LocalDate.now().plusDays(50);
        Event concert = approved("EVP Linked Show", start);
        events.save(withVenue(concert));

        Booking request = new Booking();
        request.setCheckInDate(start);
        request.setCheckOutDate(start.plusDays(1));
        request.setNumOfAdults(1);
        request.setLinkedEventId(concert.getId());
        var saved = bookingService.saveBooking(room.getId(), guest.getId(), request);
        assertEquals(200, saved.getStatusCode(), saved.getMessage());
        Booking stored = bookings.findByBookingConfirmationCode(saved.getBookingConfirmationCode()).orElseThrow();
        assertEquals(concert.getId(), stored.getLinkedEventId());
        assertTrue(stored.isEventProtected(), "snapshot of the listing's flag");

        Booking wrongDates = new Booking();
        wrongDates.setCheckInDate(start.plusDays(10));
        wrongDates.setCheckOutDate(start.plusDays(11));
        wrongDates.setNumOfAdults(1);
        wrongDates.setLinkedEventId(concert.getId());
        assertEquals(400, bookingService.saveBooking(room.getId(), guest.getId(), wrongDates).getStatusCode());
    }

    @Autowired
    private com.armastay.events.EventProtectionService protectionService;

    @Test
    void twoWorkersRefundingTheSameCaseMoveMoneyOnce() throws Exception {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "100", 40.18, 44.51);
        Event concert = approved("EVP Race Show", LocalDate.now().plusDays(30));
        Booking booking = booking(room, guest("evp-race"), concert.getId(), true);
        booking.setStatus(com.armastay.entity.BookingStatus.CONFIRMED);
        booking.setPaymentIntentId("pi_race");
        bookings.save(booking);
        EventProtectionCase offer = new EventProtectionCase();
        offer.setBookingId(booking.getId());
        offer.setEventId(concert.getId());
        offer.setKind(ProtectionCaseKind.CANCELLED);
        offer.setOfferedOptions("[\"REFUND\",\"KEEP\"]");
        offer.setDecideBy(LocalDate.now().plusDays(5));
        Long caseId = cases.save(offer).getId();

        org.mockito.Mockito.when(paymentProvider.getCharge("pi_race"))
                .thenReturn(new com.armastay.payment.PaymentCharge("ch_race", "succeeded", 20000));
        org.mockito.Mockito.when(paymentProvider.refund("pi_race")).thenAnswer(call -> {
            Thread.sleep(400); // hold the lock while "Stripe" works, so the second worker really waits
            return new com.armastay.payment.PaymentRefund("re_race", 20000L, "succeeded");
        });
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.List<java.util.concurrent.Future<?>> runs = new java.util.ArrayList<>();
        for (int worker = 0; worker < 2; worker++) {
            runs.add(pool.submit(() -> {
                start.await();
                return protectionService.refund(caseId, ProtectionCaseStatus.RESOLVED_REFUND, com.armastay.entity.ProtectionChoice.REFUND);
            }));
        }
        start.countDown();
        for (java.util.concurrent.Future<?> run : runs) {
            run.get(20, java.util.concurrent.TimeUnit.SECONDS);
        }
        pool.shutdown();

        org.mockito.Mockito.verify(paymentProvider, org.mockito.Mockito.times(1)).refund("pi_race");
        EventProtectionCase done = cases.findById(caseId).orElseThrow();
        assertEquals(ProtectionCaseStatus.RESOLVED_REFUND, done.getStatus());
        assertEquals("re_race", done.getRefundId());
        assertEquals(com.armastay.entity.BookingStatus.CANCELLED, bookings.findById(booking.getId()).orElseThrow().getStatus());
    }

    @Test
    void cancellingAnEventOpensTheCaseAfterTheCommit() throws Exception {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "100", 40.18, 44.51);
        Event concert = approved("EVP Chain Show", LocalDate.now().plusDays(35));
        Booking booking = booking(room, guest("evp-chain"), concert.getId(), true);
        booking.setStatus(com.armastay.entity.BookingStatus.CONFIRMED);
        bookings.save(booking);

        assertEquals(200, eventService.cancelEvent(concert.getId(), null, "Venue closed").getStatusCode());
        java.util.Optional<EventProtectionCase> opened = java.util.Optional.empty();
        for (int wait = 0; wait < 50 && opened.isEmpty(); wait++) {
            Thread.sleep(100); // the listener runs in the background after the commit
            opened = cases.findByBookingId(booking.getId());
        }
        assertTrue(opened.isPresent(), "a case was opened for the protected booking");
        assertEquals(ProtectionCaseStatus.OFFERED, opened.get().getStatus());
    }

    private EventProtectionCase awaitCase(Long bookingId, ProtectionCaseKind kind) throws InterruptedException {
        for (int wait = 0; wait < 60; wait++) {
            java.util.Optional<EventProtectionCase> found = cases.findByBookingId(bookingId).filter(c -> c.getKind() == kind);
            if (found.isPresent()) {
                return found.get();
            }
            Thread.sleep(100); // the listener runs in the background after the commit
        }
        throw new AssertionError("no " + kind + " case for booking " + bookingId);
    }

    private Booking confirmedStay(Room room, User guest, Event event, LocalDate in, LocalDate out) {
        Booking booking = booking(room, guest, event.getId(), true);
        booking.setCheckInDate(in);
        booking.setCheckOutDate(out);
        booking.setStatus(com.armastay.entity.BookingStatus.CONFIRMED);
        return bookings.save(booking);
    }

    @Test
    void aRescheduledEventMovesTheStayWhenTheNewDatesAreFree() throws Exception {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "100", 40.18, 44.51);
        room.setMinNights(1);
        room = roomRepository.save(room);
        LocalDate start = LocalDate.now().plusDays(60);
        Event concert = approved("EVP Move Show", start);
        User owner = guest("evp-move");
        Booking stay = confirmedStay(room, owner, concert, start, start.plusDays(2));

        assertEquals(200, eventService.rescheduleEvent(concert.getId(), null, start.plusDays(10), null, "Venue works").getStatusCode());
        EventProtectionCase offer = awaitCase(stay.getId(), ProtectionCaseKind.RESCHEDULED);
        assertEquals("[\"MOVE\",\"REFUND\"]", offer.getOfferedOptions());
        assertEquals(start.plusDays(10), offer.getNewCheckIn());

        assertEquals(200, protectionService.choose(owner, offer.getId(), "MOVE").getStatusCode());
        Booking moved = bookings.findById(stay.getId()).orElseThrow();
        assertEquals(start.plusDays(10), moved.getCheckInDate());
        assertEquals(start.plusDays(12), moved.getCheckOutDate());
        assertEquals(com.armastay.entity.BookingStatus.CONFIRMED, moved.getStatus());
        assertEquals(ProtectionCaseStatus.RESOLVED_MOVED, cases.findById(offer.getId()).orElseThrow().getStatus());
    }

    @Test
    void anotherGuestTakingTheNewDatesFirstLeavesOnlyARefund() throws Exception {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "100", 40.18, 44.51);
        room.setMinNights(1);
        room = roomRepository.save(room);
        LocalDate start = LocalDate.now().plusDays(70);
        Event concert = approved("EVP Race Dates Show", start);
        User owner = guest("evp-race-owner");
        Booking stay = confirmedStay(room, owner, concert, start, start.plusDays(2));

        assertEquals(200, eventService.rescheduleEvent(concert.getId(), null, start.plusDays(7), null, "Moved").getStatusCode());
        EventProtectionCase offer = awaitCase(stay.getId(), ProtectionCaseKind.RESCHEDULED);
        assertEquals("[\"MOVE\",\"REFUND\"]", offer.getOfferedOptions(), "free when the offer was made");

        Booking rival = new Booking();
        rival.setCheckInDate(start.plusDays(7));
        rival.setCheckOutDate(start.plusDays(9));
        rival.setNumOfAdults(1);
        assertEquals(200, bookingService.saveBooking(room.getId(), guest("evp-race-rival").getId(), rival).getStatusCode(),
                "another guest books the new dates before the choice");

        assertEquals(409, protectionService.choose(owner, offer.getId(), "MOVE").getStatusCode());
        Booking unchanged = bookings.findById(stay.getId()).orElseThrow();
        assertEquals(start, unchanged.getCheckInDate(), "the stay did not move onto taken dates");
        EventProtectionCase after = cases.findById(offer.getId()).orElseThrow();
        assertEquals(ProtectionCaseStatus.OFFERED, after.getStatus());
        assertEquals("[\"REFUND\"]", after.getOfferedOptions());
    }

    private static Event withVenue(Event event) {
        event.setLatitude(40.1860);
        event.setLongitude(44.5160);
        return event;
    }

    @Test
    void collectorHintFlagsAnEventMissingFromItsSourceWithoutChangingItsStatus() {
        Event seen = approved("EVP Seen Show", LocalDate.now().plusDays(12));
        Event gone = approved("EVP Gone Show", LocalDate.now().plusDays(13));

        eventService.flagMissingFromSource("test-source", Set.of(seen.getId()));

        assertNull(events.findById(seen.getId()).orElseThrow().getMissingFromSourceSince());
        Event flagged = events.findById(gone.getId()).orElseThrow();
        assertEquals(LocalDate.now(), flagged.getMissingFromSourceSince());
        assertEquals(EventStatus.APPROVED, flagged.getStatus(), "a hint, never a status change");

        eventService.flagMissingFromSource("test-source", Set.of(seen.getId(), gone.getId()));
        assertNull(events.findById(gone.getId()).orElseThrow().getMissingFromSourceSince(), "seen again: flag cleared");
    }
}
