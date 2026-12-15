package com.armastay.db;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.service.interfaces.IAdminRoomService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Flyway V1–V26 on an empty MySQL, Hibernate validate, and the constraints they add. */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class SchemaDbTest extends MySqlDbTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private IAdminRoomService adminRoomService;

    @Autowired
    private com.armastay.service.interfaces.IBookingService bookingService;

    @Test
    void adminCanCancelAStayWhoseCheckoutHasPassed() {
        User guest = guest("old");
        Room room = listing("Goris", PropertyKind.HOTEL, "Standard", "70", 39.51, 46.34);
        Booking finished = new Booking();
        finished.setCheckInDate(LocalDate.now().minusDays(5));
        finished.setCheckOutDate(LocalDate.now().minusDays(2));
        finished.setNumOfAdults(1);
        finished.setNumOfChildren(0);
        finished.setStatus(BookingStatus.CONFIRMED);
        finished.setBookingConfirmationCode("OLD" + room.getId());
        finished.setRoom(room);
        finished.setUser(guest);
        // Used to throw ConstraintViolationException: @Future on the entity ran on every save.
        Booking saved = bookingRepository.save(finished);

        assertEquals(200, bookingService.cancelBooking(saved.getId(), null, true).getStatusCode());
        assertEquals(BookingStatus.CANCELLED, bookingRepository.findById(saved.getId()).orElseThrow().getStatus());
    }

    @Test
    void allMigrationsApplyOnAnEmptyDatabase() {
        Integer failed = jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0", Integer.class);
        Integer latest = jdbc.queryForObject(
                "SELECT MAX(CAST(version AS UNSIGNED)) FROM flyway_schema_history WHERE version IS NOT NULL", Integer.class);
        assertEquals(0, failed);
        assertEquals(44, latest);
    }

    @Test
    void checkConstraintsRejectImpossibleRows() {
        Integer checks = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA = DATABASE()", Integer.class);
        assertTrue(checks >= 17, "expected the V25 CHECK constraints, found " + checks);

        User guest = guest("schema");
        Room room = listing("Yerevan", PropertyKind.HOTEL, "Standard", "80", 40.18, 44.51);
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "INSERT INTO reviews (rating, comment, user_id, room_id) VALUES (9, 'x', ?, ?)", guest.getId(), room.getId()));
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "UPDATE rooms SET room_price = -1 WHERE id = ?", room.getId()));

        jdbc.update("INSERT INTO reviews (rating, comment, user_id, room_id) VALUES (4, 'ok', ?, ?)", guest.getId(), room.getId());
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "INSERT INTO reviews (rating, comment, user_id, room_id) VALUES (5, 'again', ?, ?)", guest.getId(), room.getId()),
                "one review per guest per listing");
    }

    @Test
    void adminCannotDeleteAListingThatHasAPaidStay() {
        User guest = guest("paid");
        Room room = listing("Sevan", PropertyKind.HOUSE, "House", "120", 40.55, 44.95);
        Booking paid = new Booking();
        paid.setCheckInDate(LocalDate.now().plusDays(10));
        paid.setCheckOutDate(LocalDate.now().plusDays(13));
        paid.setNumOfAdults(2);
        paid.setNumOfChildren(0);
        paid.setStatus(BookingStatus.CONFIRMED);
        paid.setBookingConfirmationCode("PAID" + room.getId());
        paid.setRoom(room);
        paid.setUser(guest);
        bookingRepository.save(paid);

        assertNotEquals(200, adminRoomService.deleteRoom(room.getId()).getStatusCode());
        assertTrue(roomRepository.existsById(room.getId()));
        assertTrue(bookingRepository.existsByRoomIdAndStatusNot(room.getId(), BookingStatus.CANCELLED));
    }
}
