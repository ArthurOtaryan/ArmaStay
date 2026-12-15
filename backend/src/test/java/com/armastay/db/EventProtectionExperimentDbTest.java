package com.armastay.db;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventProtectionCase;
import com.armastay.entity.EventStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.ProtectionCaseStatus;
import com.armastay.entity.ProtectionChoice;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.events.EventProtectionService;
import com.armastay.payment.PaymentCharge;
import com.armastay.payment.PaymentRefund;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.EventProtectionCaseRepository;
import com.armastay.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

/**
 * EVP-7 experiment (correctness, not sales): failure scenarios against the real service and MySQL, with a fake Stripe
 * that counts successful refunds per payment. Writes the table "scenario → expected → actual" and the processing time
 * for N = 100 / 1000 affected bookings to target/eval/event_protection_eval.md. Invariants: no payment refunded twice,
 * no booking lost (every affected booking ends confirmed on valid dates or cancelled through a finished case).
 */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class EventProtectionExperimentDbTest extends MySqlDbTestBase {

    @Autowired
    private EventProtectionService protection;
    @Autowired
    private EventRepository events;
    @Autowired
    private BookingRepository bookings;
    @Autowired
    private EventProtectionCaseRepository cases;
    @Autowired
    private JdbcTemplate jdbc;

    /** Successful full or partial refunds per payment intent, and payments whose next refund call fails. */
    private final Map<String, AtomicInteger> refunds = new ConcurrentHashMap<>();
    private final Set<String> stripeDown = ConcurrentHashMap.newKeySet();
    private final AtomicInteger stripeCalls = new AtomicInteger();
    private final List<String[]> rows = new ArrayList<>();
    private final List<Long> touchedBookings = new ArrayList<>();
    private int counter;

    @BeforeEach
    void fakeStripe() {
        doAnswer(call -> new PaymentCharge("ch_" + call.getArgument(0), "succeeded", 20000))
                .when(paymentProvider).getCharge(anyString());
        doAnswer(call -> refundCall(call.getArgument(0), 20000L)).when(paymentProvider).refund(anyString());
        doAnswer(call -> refundCall(call.getArgument(0), call.getArgument(1))).when(paymentProvider).refund(anyString(), anyLong(), anyString());
    }

    private PaymentRefund refundCall(String paymentIntentId, long cents) {
        stripeCalls.incrementAndGet();
        if (stripeDown.remove(paymentIntentId)) {
            throw new IllegalStateException("Stripe API unavailable (simulated)");
        }
        refunds.computeIfAbsent(paymentIntentId, key -> new AtomicInteger()).incrementAndGet();
        return new PaymentRefund("re_" + paymentIntentId + "_" + refunds.get(paymentIntentId).get(), cents, "succeeded");
    }

    private int refundsOf(String paymentIntentId) {
        AtomicInteger count = refunds.get(paymentIntentId);
        return count == null ? 0 : count.get();
    }

    // ------------------------------------------------------------------ fixtures

    private Room room() {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "100", 40.18, 44.51);
        room.setMinNights(1);
        room.setEventProtection(true);
        return roomRepository.save(room);
    }

    private Event event(LocalDate start) {
        Event event = new Event();
        String title = "EVP experiment " + (++counter) + " " + System.nanoTime();
        event.setTitle(title);
        event.setTitleNormalized(title.toLowerCase());
        event.setCategory(EventCategory.CONCERT);
        event.setStartsOn(start);
        event.setEndsOn(start);
        event.setCity("Yerevan");
        event.setLatitude(40.186);
        event.setLongitude(44.515);
        event.setSourceName("experiment");
        event.setStatus(EventStatus.APPROVED);
        return events.save(event);
    }

    private Booking stay(Room room, User guest, Event event, LocalDate in, int nights, boolean protectedFlag, String paymentIntentId) {
        Booking booking = new Booking();
        booking.setRoom(room);
        booking.setUser(guest);
        booking.setCheckInDate(in);
        booking.setCheckOutDate(in.plusDays(nights));
        booking.setNumOfAdults(2);
        booking.setTotalNumOfGuest(2);
        booking.setTotalPrice(new BigDecimal("200.00"));
        booking.setBookingConfirmationCode("EXP" + System.nanoTime() % 10_000_000_000L);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setPaymentIntentId(paymentIntentId);
        booking.setLinkedEventId(event == null ? null : event.getId());
        booking.setEventProtected(protectedFlag);
        Booking saved = bookings.save(booking);
        if (event != null) {
            touchedBookings.add(saved.getId());
        }
        return saved;
    }

    /** The admin action without its background listener: status changed, then the handler called directly. */
    private void cancel(Event event) {
        jdbc.update("UPDATE events SET status = 'CANCELLED' WHERE id = ?", event.getId());
        protection.onEventCancelled(event.getId());
    }

    private void reschedule(Event event, LocalDate newStart) {
        LocalDate previous = event.getStartsOn();
        jdbc.update("UPDATE events SET status = 'RESCHEDULED', starts_on = ?, ends_on = ?, original_starts_on = ?, original_ends_on = ? WHERE id = ?",
                newStart, newStart, previous, previous, event.getId());
        protection.onEventRescheduled(event.getId(), previous);
    }

    private EventProtectionCase caseOf(Booking booking) {
        return cases.findByBookingId(booking.getId()).orElse(null);
    }

    private Booking reread(Booking booking) {
        return bookings.findById(booking.getId()).orElseThrow();
    }

    private void row(String scenario, String expected, String actual, boolean ok) {
        rows.add(new String[]{scenario, expected, actual, ok ? "✅" : "❌"});
    }

    // ------------------------------------------------------------------ experiment

    @Test
    void failureScenariosAndTiming() throws Exception {
        LocalDate base = LocalDate.now().plusDays(40);

        // 1. Normal path: cancelled event, guest asks for the refund.
        {
            Room room = room();
            Event concert = event(base);
            User guest = guest("exp-refund");
            Booking booking = stay(room, guest, concert, base.minusDays(1), 2, true, "pi_s1");
            cancel(concert);
            int status = protection.choose(guest, caseOf(booking).getId(), "REFUND").getStatusCode();
            boolean ok = status == 200 && refundsOf("pi_s1") == 1 && reread(booking).getStatus() == BookingStatus.CANCELLED
                    && caseOf(booking).getStatus() == ProtectionCaseStatus.RESOLVED_REFUND;
            row("Событие отменено, гость выбрал возврат", "1 возврат, бронь CANCELLED, случай RESOLVED_REFUND",
                    "HTTP " + status + ", возвратов " + refundsOf("pi_s1") + ", бронь " + reread(booking).getStatus() + ", случай " + caseOf(booking).getStatus(), ok);
        }

        // 2. Double click: the same choice sent twice.
        {
            Room room = room();
            Event concert = event(base.plusDays(1));
            User guest = guest("exp-double");
            Booking booking = stay(room, guest, concert, base, 2, true, "pi_s2");
            cancel(concert);
            Long caseId = caseOf(booking).getId();
            int first = protection.choose(guest, caseId, "REFUND").getStatusCode();
            int second = protection.choose(guest, caseId, "REFUND").getStatusCode();
            boolean ok = first == 200 && second != 200 && refundsOf("pi_s2") == 1;
            row("Двойной вызов: выбор «возврат» отправлен дважды", "второй запрос отклонён, 1 возврат",
                    "HTTP " + first + " / " + second + ", возвратов " + refundsOf("pi_s2"), ok);
        }

        // 3. Two workers refund the same case at the same moment (guest click + daily job).
        {
            Room room = room();
            Event concert = event(base.plusDays(2));
            Booking booking = stay(room, guest("exp-parallel"), concert, base.plusDays(1), 2, true, "pi_s3");
            cancel(concert);
            Long caseId = caseOf(booking).getId();
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            List<Future<?>> runs = new ArrayList<>();
            for (int worker = 0; worker < 2; worker++) {
                runs.add(pool.submit(() -> {
                    start.await();
                    return protection.refund(caseId, ProtectionCaseStatus.RESOLVED_REFUND, ProtectionChoice.REFUND);
                }));
            }
            start.countDown();
            for (Future<?> run : runs) {
                run.get(30, TimeUnit.SECONDS);
            }
            pool.shutdown();
            boolean ok = refundsOf("pi_s3") == 1 && caseOf(booking).getStatus() == ProtectionCaseStatus.RESOLVED_REFUND;
            row("Гонка: два потока возвращают один случай одновременно", "1 возврат (блокировка строки случая)",
                    "возвратов " + refundsOf("pi_s3") + ", случай " + caseOf(booking).getStatus(), ok);
        }

        // 4. The cancellation is processed twice (listener re-run, admin double action).
        {
            Room room = room();
            Event concert = event(base.plusDays(3));
            Booking booking = stay(room, guest("exp-twice"), concert, base.plusDays(2), 2, true, "pi_s4");
            cancel(concert);
            EventProtectionService.CancelOutcome again = protection.onEventCancelled(concert.getId());
            Integer rowsForBooking = jdbc.queryForObject("SELECT COUNT(*) FROM event_protection_cases WHERE booking_id = ?", Integer.class, booking.getId());
            boolean ok = again.offered() == 0 && rowsForBooking == 1 && refundsOf("pi_s4") == 0;
            row("Обработка отмены события запущена второй раз", "новых предложений 0, один случай на бронь, денег не тронуто",
                    "предложено повторно " + again.offered() + ", случаев " + rowsForBooking + ", возвратов " + refundsOf("pi_s4"), ok);
        }

        // 5. Stripe is down when the guest asks for the refund; the daily job retries.
        {
            Room room = room();
            Event concert = event(base.plusDays(4));
            User guest = guest("exp-stripe");
            Booking booking = stay(room, guest, concert, base.plusDays(3), 2, true, "pi_s5");
            cancel(concert);
            stripeDown.add("pi_s5");
            int status = protection.choose(guest, caseOf(booking).getId(), "REFUND").getStatusCode();
            ProtectionCaseStatus afterFailure = caseOf(booking).getStatus();
            BookingStatus bookingAfterFailure = reread(booking).getStatus();
            protection.processDue();
            boolean ok = afterFailure == ProtectionCaseStatus.FAILED && bookingAfterFailure == BookingStatus.CONFIRMED
                    && caseOf(booking).getStatus() == ProtectionCaseStatus.RESOLVED_REFUND && refundsOf("pi_s5") == 1
                    && reread(booking).getStatus() == BookingStatus.CANCELLED;
            row("Stripe упал во время возврата", "FAILED, бронь не потеряна; ежедневная задача повторяет → 1 возврат",
                    "HTTP " + status + ", после сбоя " + afterFailure + "/" + bookingAfterFailure + ", после повтора " + caseOf(booking).getStatus()
                            + ", возвратов " + refundsOf("pi_s5"), ok);
        }

        // 6. The guest cancelled the booking themselves after the offer and before choosing.
        {
            Room room = room();
            Event concert = event(base.plusDays(5));
            User guest = guest("exp-cancelled");
            Booking booking = stay(room, guest, concert, base.plusDays(4), 2, true, "pi_s6");
            cancel(concert);
            Booking own = reread(booking);
            own.setStatus(BookingStatus.CANCELLED);
            bookings.save(own);
            int status = protection.choose(guest, caseOf(booking).getId(), "REFUND").getStatusCode();
            boolean ok = refundsOf("pi_s6") == 0 && caseOf(booking).getStatus() == ProtectionCaseStatus.CLOSED;
            row("Бронь уже отменена гостем до выбора", "защита деньги не двигает (их вернула обычная отмена), случай CLOSED",
                    "HTTP " + status + ", возвратов по защите " + refundsOf("pi_s6") + ", случай " + caseOf(booking).getStatus(), ok);
        }

        // 7. Event moved to dates where the listing is already booked.
        {
            Room room = room();
            Event festival = event(base.plusDays(10));
            User guest = guest("exp-taken");
            Booking booking = stay(room, guest, festival, base.plusDays(10), 2, true, "pi_s7");
            stay(room, guest("exp-taken-other"), null, base.plusDays(17), 2, false, "pi_s7_other");
            reschedule(festival, base.plusDays(17));
            EventProtectionCase offer = caseOf(booking);
            boolean ok = offer != null && "[\"REFUND\"]".equals(offer.getOfferedOptions())
                    && reread(booking).getCheckInDate().equals(base.plusDays(10)) && refundsOf("pi_s7") == 0;
            row("Событие перенесено на занятые даты", "предложен только возврат, бронь на старых датах",
                    "варианты " + (offer == null ? "нет случая" : offer.getOfferedOptions()) + ", заезд " + reread(booking).getCheckInDate(), ok);
        }

        // 8. Race for the new dates: free at the offer, taken by another guest before the choice.
        {
            Room room = room();
            Event festival = event(base.plusDays(20));
            User guest = guest("exp-race");
            Booking booking = stay(room, guest, festival, base.plusDays(20), 2, true, "pi_s8");
            reschedule(festival, base.plusDays(27));
            String offered = caseOf(booking).getOfferedOptions();
            stay(room, guest("exp-race-rival"), null, base.plusDays(27), 2, false, "pi_s8_rival");
            int move = protection.choose(guest, caseOf(booking).getId(), "MOVE").getStatusCode();
            String left = caseOf(booking).getOfferedOptions();
            Integer overlaps = jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE room_id = ? AND status = 'CONFIRMED' "
                    + "AND check_in_date < ? AND check_out_date > ?", Integer.class, room.getId(), base.plusDays(29), base.plusDays(27));
            int refund = protection.choose(guest, caseOf(booking).getId(), "REFUND").getStatusCode();
            boolean ok = "[\"MOVE\",\"REFUND\"]".equals(offered) && move == 409 && "[\"REFUND\"]".equals(left)
                    && overlaps == 1 && refund == 200 && refundsOf("pi_s8") == 1;
            row("Гонка за новые даты: их заняли между предложением и выбором", "MOVE → 409, двойного заселения нет, остаётся возврат",
                    "сначала " + offered + ", MOVE → HTTP " + move + ", осталось " + left + ", броней на новых датах " + overlaps
                            + ", затем возврат HTTP " + refund, ok);
        }

        // 9. The guest did not answer in time; the daily job runs twice.
        {
            Room room = room();
            Event concert = event(base.plusDays(30));
            Booking booking = stay(room, guest("exp-expired"), concert, base.plusDays(29), 2, true, "pi_s9");
            cancel(concert);
            jdbc.update("UPDATE event_protection_cases SET decide_by = ? WHERE booking_id = ?", LocalDate.now().minusDays(1), booking.getId());
            protection.processDue();
            protection.processDue();
            boolean ok = caseOf(booking).getStatus() == ProtectionCaseStatus.EXPIRED_REFUNDED && refundsOf("pi_s9") == 1
                    && reread(booking).getStatus() == BookingStatus.CANCELLED;
            row("Истёк срок выбора (задача запущена дважды)", "возврат по умолчанию, ровно 1",
                    "случай " + caseOf(booking).getStatus() + ", возвратов " + refundsOf("pi_s9"), ok);
        }

        // 10. Booking without protection.
        {
            Room room = room();
            Event concert = event(base.plusDays(31));
            Booking booking = stay(room, guest("exp-unprotected"), concert, base.plusDays(30), 2, false, "pi_s10");
            cancel(concert);
            boolean ok = caseOf(booking) == null && refundsOf("pi_s10") == 0 && reread(booking).getStatus() == BookingStatus.CONFIRMED;
            row("Бронь без защиты, событие отменено", "только уведомление, бронь и деньги не трогаются",
                    "случай " + (caseOf(booking) == null ? "нет" : caseOf(booking).getStatus()) + ", возвратов " + refundsOf("pi_s10")
                            + ", бронь " + reread(booking).getStatus(), ok);
        }

        // 11. Move chosen twice.
        {
            Room room = room();
            Event festival = event(base.plusDays(40));
            User guest = guest("exp-move-twice");
            Booking booking = stay(room, guest, festival, base.plusDays(40), 2, true, "pi_s11");
            reschedule(festival, base.plusDays(50));
            Long caseId = caseOf(booking).getId();
            int first = protection.choose(guest, caseId, "MOVE").getStatusCode();
            int second = protection.choose(guest, caseId, "MOVE").getStatusCode();
            LocalDate in = reread(booking).getCheckInDate();
            boolean ok = first == 200 && second != 200 && in.equals(base.plusDays(50)) && refundsOf("pi_s11") <= 1;
            row("Двойной вызов: выбор «перенести» отправлен дважды", "бронь сдвинута один раз (на +10 дней, не +20)",
                    "HTTP " + first + " / " + second + ", новый заезд +" + (in.toEpochDay() - base.plusDays(40).toEpochDay()) + " дн.", ok);
        }

        // Invariants over every booking touched above.
        int doubleRefunds = (int) refunds.values().stream().filter(count -> count.get() > 1).count();
        int lost = 0;
        for (Long id : touchedBookings) {
            Booking booking = bookings.findById(id).orElse(null);
            EventProtectionCase protectionCase = booking == null ? null : cases.findByBookingId(id).orElse(null);
            boolean confirmedOk = booking != null && booking.getStatus() == BookingStatus.CONFIRMED
                    && booking.getCheckOutDate().isAfter(booking.getCheckInDate());
            boolean cancelledOk = booking != null && booking.getStatus() == BookingStatus.CANCELLED
                    && (protectionCase == null || protectionCase.getStatus() != ProtectionCaseStatus.FAILED);
            if (!confirmedOk && !cancelledOk) {
                lost++;
            }
        }

        // Timing: N affected protected bookings for one cancelled event.
        List<String[]> timing = new ArrayList<>();
        for (int n : new int[]{100, 1000}) {
            timing.add(time(n, base.plusDays(60 + n / 100)));
        }

        write(doubleRefunds, lost, timing);
        assertEquals(0, doubleRefunds, "no payment refunded twice");
        assertEquals(0, lost, "no booking lost");
        assertTrue(rows.stream().allMatch(r -> "✅".equals(r[3])), "all scenarios as expected: " + table());
    }

    private String[] time(int n, LocalDate start) {
        Event concert = event(start);
        List<Room> rooms = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            rooms.add(room());
        }
        User guest = guest("exp-load-" + n);
        List<Booking> batch = new ArrayList<>();
        String prefix = "pi_t" + n + "_";
        for (int i = 0; i < n; i++) {
            Booking booking = new Booking();
            booking.setRoom(rooms.get(i % rooms.size()));
            booking.setUser(guest);
            booking.setCheckInDate(start.minusDays(1));
            booking.setCheckOutDate(start.plusDays(1));
            booking.setNumOfAdults(2);
            booking.setTotalNumOfGuest(2);
            booking.setTotalPrice(new BigDecimal("200.00"));
            booking.setBookingConfirmationCode("LD" + n + "-" + i + "-" + System.nanoTime() % 1_000_000);
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setPaymentIntentId(prefix + i);
            booking.setLinkedEventId(concert.getId());
            booking.setEventProtected(true);
            batch.add(booking);
        }
        bookings.saveAll(batch);

        jdbc.update("UPDATE events SET status = 'CANCELLED' WHERE id = ?", concert.getId());
        long t0 = System.nanoTime();
        EventProtectionService.CancelOutcome outcome = protection.onEventCancelled(concert.getId());
        long offerMs = (System.nanoTime() - t0) / 1_000_000;

        jdbc.update("UPDATE event_protection_cases SET decide_by = ? WHERE event_id = ?", LocalDate.now().minusDays(1), concert.getId());
        long t1 = System.nanoTime();
        protection.processDue();
        long refundMs = (System.nanoTime() - t1) / 1_000_000;

        int refunded = 0;
        int twice = 0;
        for (int i = 0; i < n; i++) {
            int count = refundsOf(prefix + i);
            refunded += count > 0 ? 1 : 0;
            twice += count > 1 ? 1 : 0;
        }
        Integer expired = jdbc.queryForObject("SELECT COUNT(*) FROM event_protection_cases WHERE event_id = ? AND status = 'EXPIRED_REFUNDED'",
                Integer.class, concert.getId());
        assertEquals(n, outcome.offered());
        assertEquals(n, refunded);
        assertEquals(0, twice);
        return new String[]{String.valueOf(n), String.valueOf(outcome.offered()), String.valueOf(offerMs),
                String.format("%.1f", offerMs / (double) n), String.valueOf(refundMs), String.format("%.1f", refundMs / (double) n),
                refunded + " / " + expired + " / " + twice};
    }

    private String table() {
        StringBuilder out = new StringBuilder("| # | Сценарий | Ожидаемо | Фактически | |\n|---|---|---|---|---|\n");
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            out.append("| ").append(i + 1).append(" | ").append(r[0]).append(" | ").append(r[1]).append(" | ")
                    .append(r[2]).append(" | ").append(r[3]).append(" |\n");
        }
        return out.toString();
    }

    private void write(int doubleRefunds, int lost, List<String[]> timing) throws IOException {
        StringBuilder out = new StringBuilder("# Event protection experiment (generated by EventProtectionExperimentDbTest)\n\n");
        out.append("Run: ").append(java.time.LocalDateTime.now().withNano(0)).append(", MySQL, fake Stripe (no network).\n\n");
        out.append(table()).append('\n');
        out.append("Invariants: payments refunded twice = ").append(doubleRefunds).append(", lost bookings = ").append(lost)
                .append(", bookings checked = ").append(touchedBookings.size()).append(", Stripe calls = ").append(stripeCalls.get()).append("\n\n");
        out.append("| N | cases offered | offer, ms | ms / booking | refund job, ms | ms / booking | refunded / EXPIRED_REFUNDED / twice |\n");
        out.append("|---|---|---|---|---|---|---|\n");
        for (String[] t : timing) {
            out.append("| ").append(String.join(" | ", t)).append(" |\n");
        }
        Path file = Path.of("target", "eval", "event_protection_eval.md");
        Files.createDirectories(file.getParent());
        Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        System.out.println(out);
    }
}
