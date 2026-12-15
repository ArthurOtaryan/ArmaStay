package com.armastay.db;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Itinerary;
import com.armastay.entity.ItineraryLeg;
import com.armastay.entity.ItineraryLegStatus;
import com.armastay.entity.ItineraryStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ItineraryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** RTE-1: migration V36 on MySQL — itineraries, ordered legs, the booking link and the saga journal. */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class ItineraryDbTest extends MySqlDbTestBase {

    @Autowired
    private ItineraryRepository itineraries;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private JdbcTemplate jdbc;

    private ItineraryLeg leg(int seq, Room room, LocalDate in, int nights) {
        ItineraryLeg leg = new ItineraryLeg();
        leg.setSeq(seq);
        leg.setPlace(room.getCity());
        leg.setRoomId(room.getId());
        leg.setCheckIn(in);
        leg.setCheckOut(in.plusDays(nights));
        leg.setPriceTotal(new BigDecimal("100.00"));
        return leg;
    }

    private Itinerary route(User guest, Room first, Room second) {
        LocalDate start = LocalDate.now().plusDays(30);
        Itinerary itinerary = new Itinerary();
        itinerary.setGuestId(guest.getId());
        itinerary.setAdults(2);
        itinerary.addLeg(leg(1, first, start, 2));
        itinerary.addLeg(leg(2, second, start.plusDays(2), 1));
        return itineraries.save(itinerary);
    }

    @Test
    void routeWithOrderedLegsIsStoredAndReadBack() {
        User guest = guest("route-guest");
        Room yerevan = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "80", 40.18, 44.51);
        Room dilijan = listing("Dilijan", PropertyKind.HOUSE, "Apartment", "60", 40.74, 44.86);
        Itinerary saved = route(guest, yerevan, dilijan);

        Itinerary read = itineraries.findWithLegs(saved.getId()).orElseThrow();
        assertEquals(ItineraryStatus.DRAFT, read.getStatus());
        assertEquals(2, read.getLegs().size());
        assertEquals("Yerevan", read.getLegs().get(0).getPlace());
        assertEquals(ItineraryLegStatus.PLANNED, read.getLegs().get(1).getStatus());
        assertEquals(read.getLegs().get(0).getCheckOut(), read.getLegs().get(1).getCheckIn());
    }

    @Test
    void databaseRejectsDuplicateSeqUnknownStatusAndBadDates() {
        User guest = guest("route-checks");
        Room room = listing("Sevan", PropertyKind.HOUSE, "Apartment", "70", 40.55, 44.95);
        Itinerary saved = route(guest, room, room);
        LocalDate day = LocalDate.now().plusDays(60);

        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO itinerary_legs (itinerary_id, seq, place, room_id, check_in, check_out, price_total) "
                        + "VALUES (?, 1, 'Sevan', ?, ?, ?, 10)", saved.getId(), room.getId(), day, day.plusDays(1)),
                "seq is unique within a route");
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO itinerary_legs (itinerary_id, seq, place, room_id, check_in, check_out, price_total) "
                        + "VALUES (?, 3, 'Sevan', ?, ?, ?, 10)", saved.getId(), room.getId(), day, day),
                "check_out must be after check_in");
        assertThrows(Exception.class, () -> jdbc.update(
                "UPDATE itineraries SET status = 'LOST' WHERE id = ?", saved.getId()), "unknown status");
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO itinerary_saga_steps (itinerary_id, step, outcome) VALUES (?, 'HOLD', 'MAYBE')",
                saved.getId()), "unknown saga outcome");
    }

    @Test
    void bookingKeepsItsRouteLinkAndLosesItWhenTheRouteIsDeleted() {
        User guest = guest("route-link");
        Room yerevan = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "80", 40.18, 44.51);
        Itinerary saved = route(guest, yerevan, yerevan);

        Booking hold = new Booking();
        hold.setRoom(yerevan);
        hold.setUser(guest);
        hold.setCheckInDate(LocalDate.now().plusDays(30));
        hold.setCheckOutDate(LocalDate.now().plusDays(32));
        hold.setNumOfAdults(2);
        hold.setTotalPrice(new BigDecimal("160.00"));
        hold.setBookingConfirmationCode("RTE" + System.nanoTime() % 1_000_000_000);
        hold.setStatus(BookingStatus.PENDING_PAYMENT);
        hold.setItineraryId(saved.getId());
        Long bookingId = bookings.save(hold).getId();
        assertEquals(saved.getId(), bookings.findById(bookingId).orElseThrow().getItineraryId());

        jdbc.update("INSERT INTO itinerary_saga_steps (itinerary_id, step, leg_seq, outcome) VALUES (?, 'HOLD', 1, 'DONE')",
                saved.getId());
        jdbc.update("DELETE FROM itineraries WHERE id = ?", saved.getId());
        assertNull(jdbc.queryForObject("SELECT itinerary_id FROM bookings WHERE id = ?", Long.class, bookingId),
                "ON DELETE SET NULL keeps the booking");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM itinerary_legs WHERE itinerary_id = ?",
                Integer.class, saved.getId()), "legs go with their route");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM itinerary_saga_steps WHERE itinerary_id = ?",
                Integer.class, saved.getId()), "journal goes with its route");
    }
}
