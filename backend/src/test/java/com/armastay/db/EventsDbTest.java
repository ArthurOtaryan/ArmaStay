package com.armastay.db;

import com.armastay.dto.EventDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventStatus;
import com.armastay.events.EventExtractor;
import com.armastay.repository.EventRepository;
import com.armastay.service.interfaces.IEventService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class EventsDbTest extends MySqlDbTestBase {

    @Autowired
    private IEventService eventService;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private EventDTO dto(String title, LocalDate day) {
        EventDTO dto = new EventDTO();
        dto.setTitle(title);
        dto.setCategory("CONCERT");
        dto.setStartsOn(day);
        dto.setCity("Ереван");
        dto.setVenueName("Yerevan Opera");
        dto.setPopularity(3);
        return dto;
    }

    @Test
    void adminCreatesAnEventWithCanonicalCityAndCatalogVenue() {
        Response response = eventService.createEvent(dto("DB Night " + System.nanoTime(), LocalDate.now().plusDays(20)));

        assertEquals(200, response.getStatusCode(), response.getMessage());
        assertEquals("Yerevan", response.getEvent().getCity());
        assertEquals("Armenian National Opera and Ballet Theatre", response.getEvent().getVenueName());
        assertEquals("PENDING_REVIEW", response.getEvent().getStatus());
        assertEquals(409, eventService.createEvent(dto(response.getEvent().getTitle(), response.getEvent().getStartsOn())).getStatusCode());
    }

    @Test
    void duplicateUpdatesTheEventButKeepsItsReviewStatus() {
        String title = "Upsert Fest " + System.nanoTime();
        Long id = eventService.createEvent(dto(title, LocalDate.now().plusDays(30))).getEvent().getId();
        eventService.setStatus(id, "APPROVED");

        Event again = new Event();
        again.setTitle(title.toUpperCase());
        again.setTitleNormalized(EventExtractor.normalizeTitle(title));
        again.setCategory(EventCategory.FESTIVAL);
        again.setStartsOn(LocalDate.now().plusDays(30));
        again.setEndsOn(LocalDate.now().plusDays(32));
        again.setCity("Yerevan");
        again.setPopularity(5);
        eventService.upsert(again);

        Event stored = eventRepository.findById(id).orElseThrow();
        assertEquals(EventStatus.APPROVED, stored.getStatus());
        assertEquals(5, stored.getPopularity());
        assertEquals(LocalDate.now().plusDays(32), stored.getEndsOn());
    }

    @Test
    void databaseRejectsBadPopularityAndBackwardsDates() {
        assertThrows(Exception.class, () -> jdbcTemplate.update(
                "INSERT INTO events (title, title_normalized, category, starts_on, ends_on, city, popularity) "
                        + "VALUES ('x', 'x1', 'CONCERT', '2030-01-02', '2030-01-02', 'Yerevan', 9)"));
        assertThrows(Exception.class, () -> jdbcTemplate.update(
                "INSERT INTO events (title, title_normalized, category, starts_on, ends_on, city, popularity) "
                        + "VALUES ('x', 'x2', 'CONCERT', '2030-01-02', '2030-01-01', 'Yerevan', 2)"));
        assertTrue(eventService.listEvents("NOPE").getStatusCode() == 400);
    }
}
