package com.armastay.db;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.tools.DirectSearchFastPath.FastSearchAnswer;
import com.armastay.ai.tools.EventChatResponder;
import com.armastay.entity.Event;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.EventRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CON-5: the concierge scene end to end on MySQL, by the rules alone (no model): the same request in three languages
 * finds exactly the three flats that fit, and the "quiet by description" one is left out with the reason.
 */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = {"concierge.demo.enabled=true", "honesty.host-grace-days=0"})
class DemoConciergeDbTest extends MySqlDbTestBase {

    private static final Set<String> FITTING = Set.of("Demo: Opera Courtyard Flat", "Demo: Maple Yard Studio",
            "Demo: Գրադարանի փողոցի բնակարան");

    @Autowired
    private org.springframework.beans.factory.config.AutowireCapableBeanFactory factory;
    @Autowired
    private EventRepository events;
    @Autowired
    private EventChatResponder responder;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> market = new ArrayList<>();

    @AfterEach
    void hide() {
        market.forEach(id -> jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE id = ?", id));
        jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE is_demo = TRUE AND city = 'Yerevan'");
        jdbc.update("UPDATE events SET status = 'REJECTED' WHERE title LIKE 'Demo: Concierge%'");
    }

    @Test
    void theSceneWorksInThreeLanguagesAndSeedsOnce() throws Exception {
        // The test database keeps other classes' Yerevan listings; only this market decides the usual price here.
        jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE city = 'Yerevan'");
        for (int price : new int[]{48, 49, 50, 50, 51, 52, 53}) {
            Room room = listing("Yerevan", PropertyKind.HOUSE, "Apartment", String.valueOf(price), 40.2100, 44.4900);
            market.add(room.getId());
        }
        user("seed.host01@armastay.local");
        for (int i = 5; i <= 8; i++) {
            user("seed.user0" + i + "@armastay.local");
        }

        seed();
        Event concert = concert();
        long listings = demoCount();
        assertEquals(6, listings);
        seed();
        assertEquals(listings, demoCount(), "a second start adds nothing");
        assertEquals(concert.getId(), concert().getId());

        LocalDate day = concert.getStartsOn();
        String[] ru = {"января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря"};
        String[] hy = {"Հունվարի", "Փետրվարի", "Մարտի", "Ապրիլի", "Մայիսի", "Հունիսի", "Հուլիսի", "Օգոստոսի", "Սեպտեմբերի", "Հոկտեմբերի", "Նոյեմբերի", "Դեկտեմբերի"};
        List<String> requests = List.of(
                "Еду на концерт в Ереване " + day.getDayOfMonth() + " " + ru[day.getMonthValue() - 1]
                        + ". Найди тихое жильё рядом, чтобы не переплатить и с защитой, если концерт отменят.",
                hy[day.getMonthValue() - 1] + " " + day.getDayOfMonth() + "-ին Երևանում համերգի եմ գնում։ Գտիր հանգիստ բնակարան մոտակայքում, "
                        + "որ չգերավճարեմ, և պաշտպանությամբ, եթե համերգը չեղարկվի։",
                "I'm going to a concert in Yerevan on " + day.format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH))
                        + ". Find a quiet place nearby, I don't want to overpay, with protection if the concert is cancelled.");
        for (String request : requests) {
            FastSearchAnswer answer = responder.answerByRules(request).orElseThrow(() -> new AssertionError("no event found: " + request));
            JsonNode data = mapper.readTree(answer.toolResultJson()).path("data");
            List<String> names = new ArrayList<>();
            data.path("rooms").forEach(room -> names.add(room.path("hotelName").asText()));
            assertEquals(FITTING, names.stream().collect(Collectors.toSet()), request);
            for (JsonNode room : data.path("rooms")) {
                JsonNode evidence = room.path("evidence");
                assertEquals("GREEN", room.path("priceFairness").path("color").asText());
                assertTrue(evidence.path("protection").asBoolean());
                assertTrue(evidence.path("venueKm").asDouble() < 5);
                assertTrue(evidence.path("proofs").get(0).path("confirmed").asInt() >= 3);
            }
            assertEquals("Demo: Silent Night Flat", data.path("excludedContradicted").get(0).path("name").asText(),
                    "quiet by its description, left out by the reviews");
            assertEquals(1, data.path("excludedContradicted").size());
            assertTrue(answer.reply().contains("🤫") && answer.reply().contains("🟢") && answer.reply().contains("🛡")
                    && answer.reply().contains("🎵") && answer.reply().contains("🚫"), answer.reply());
            assertTrue(answer.reply().contains("?event=" + concert.getId()), answer.reply());
            assertFalse(answer.reply().contains("Premium Quiet Loft"), "far above the usual price");
            assertFalse(answer.reply().contains("Quiet Garden Room"), "no event protection");
        }
    }

    private void seed() {
        Object events = construct("com.armastay.config.seed.DemoEventSeeder", null);
        Object seeder = construct("com.armastay.config.seed.DemoConciergeSeeder", events);
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(seeder, "seed");
    }

    /** Builds a dev-only seeder by hand from the beans of this context. */
    private Object construct(String className, Object eventSeeder) {
        try {
            java.lang.reflect.Constructor<?> constructor = Class.forName(className).getConstructors()[0];
            Object[] arguments = new Object[constructor.getParameterCount()];
            Class<?>[] types = constructor.getParameterTypes();
            for (int i = 0; i < types.length; i++) {
                arguments[i] = types[i] == boolean.class ? Boolean.TRUE
                        : eventSeeder != null && types[i].isInstance(eventSeeder) ? eventSeeder
                        : factory.resolveNamedBean(types[i]).getBeanInstance();
            }
            return constructor.newInstance(arguments);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Event concert() {
        List<Event> found = events.findAll().stream().filter(event -> event.getTitle().startsWith("Demo: Concierge")
                && event.getStatus().isActive()).toList();
        assertEquals(1, found.size());
        return found.get(0);
    }

    private long demoCount() {
        return roomRepository.findByDemoTrueOrderByIdAsc().stream().filter(room -> "Yerevan".equals(room.getCity())).count();
    }

    private void user(String email) {
        if (userRepository.findByEmail(email).isEmpty()) {
            User user = guest("seed");
            user.setEmail(email);
            userRepository.save(user);
        }
    }
}
