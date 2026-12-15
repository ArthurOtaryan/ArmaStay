package com.armastay.config.seed;

import com.armastay.entity.AudienceScope;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventStatus;
import com.armastay.events.EventExtractor;
import com.armastay.events.VenueCatalog;
import com.armastay.repository.EventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Invented demo events (is_demo = true, titles start with "Demo:") so the events features can be
 * shown offline. Dates are relative to today; when every demo event is over, the set is recreated.
 * Not real events: the README and the admin page say so.
 */
@Component
@Profile("dev")
@Order(110)
public class DemoEventSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoEventSeeder.class);

    record DemoEvent(String title, EventCategory category, int startsInDays, int days, String city, String venue,
                     Integer attendance, AudienceScope scope, int popularity, String reason, EventStatus status) {
    }

    static final List<DemoEvent> DEMO_EVENTS = List.of(
            new DemoEvent("Demo: Yerevan Winter Jazz Night", EventCategory.CONCERT, 9, 1, "Yerevan",
                    "Aram Khachaturian Concert Hall", null, AudienceScope.NATIONAL, 3,
                    "Demo data: a known jazz line-up in the main concert hall.", EventStatus.APPROVED),
            new DemoEvent("Demo: Armenian Rock Arena Show", EventCategory.CONCERT, 17, 1, "Yerevan",
                    "Karen Demirchyan Sports and Concert Complex", 8008, AudienceScope.DIASPORA, 4,
                    "Demo data: arena show, fans travel from the regions and the diaspora.", EventStatus.APPROVED),
            new DemoEvent("Demo: Gyumri Craft Festival", EventCategory.FESTIVAL, 24, 3, "Gyumri",
                    "Vardanants Square", null, AudienceScope.NATIONAL, 3,
                    "Demo data: three-day open-air festival in the city centre.", EventStatus.APPROVED),
            new DemoEvent("Demo: Republican Stadium Cup Final", EventCategory.SPORT, 31, 1, "Yerevan",
                    "Vazgen Sargsyan Republican Stadium", 14403, AudienceScope.INTERNATIONAL, 5,
                    "Demo data: international final with visiting fans.", EventStatus.APPROVED),
            new DemoEvent("Demo: Garni Midsummer Music Evening", EventCategory.CONCERT, 38, 1, "Garni",
                    "Garni Temple", null, AudienceScope.LOCAL, 2,
                    "Demo data: small open-air evening at the temple.", EventStatus.APPROVED),
            new DemoEvent("Demo: Dilijan Chamber Music Days", EventCategory.FESTIVAL, 45, 4, "Dilijan",
                    null, null, AudienceScope.INTERNATIONAL, 3,
                    "Demo data: chamber festival with foreign performers.", EventStatus.PENDING_REVIEW)
    );

    private final EventRepository eventRepository;
    private final VenueCatalog venueCatalog;
    private final Clock clock;

    public DemoEventSeeder(EventRepository eventRepository, VenueCatalog venueCatalog, Clock clock) {
        this.eventRepository = eventRepository;
        this.venueCatalog = venueCatalog;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(String... args) {
        LocalDate today = LocalDate.now(clock);
        List<Event> demo = eventRepository.findAll().stream().filter(Event::isDemo)
                .filter(event -> !event.getTitle().startsWith(DemoProtectionSeeder.TITLE_PREFIX)
                        && !event.getTitle().startsWith(DemoConciergeSeeder.TITLE_PREFIX)
                        && !event.getTitle().startsWith(DemoEgyptSeeder.TITLE_PREFIX)).toList();
        if (demo.stream().anyMatch(event -> !event.getEndsOn().isBefore(today))) {
            return;
        }
        eventRepository.deleteAll(demo);
        for (DemoEvent spec : DEMO_EVENTS) {
            eventRepository.save(toEvent(spec, today));
        }
        log.info("Demo events created: {} (is_demo = true)", DEMO_EVENTS.size());
    }

    /**
     * For the demo reset: every event of the set with dates from today. Rows in {@code untouchable} (other people's
     * bookings or price decisions depend on them) are never changed; while one of them is still ahead, no second event with its title is added.
     */
    @Transactional
    public void recreate(java.util.Set<Long> untouchable) {
        LocalDate today = LocalDate.now(clock);
        java.util.Set<String> kept = eventRepository.findAllById(untouchable).stream()
                .filter(event -> event.getStatus().isActive() && !event.getEndsOn().isBefore(today)).map(Event::getTitle)
                .collect(java.util.stream.Collectors.toSet());
        for (DemoEvent spec : DEMO_EVENTS) {
            if (kept.contains(spec.title())) {
                continue;
            }
            Event fresh = toEvent(spec, today);
            // A retired event of an earlier reset on the same day: the unique key allows only one row.
            Event event = eventRepository.findByTitleNormalizedAndStartsOnAndCity(
                    fresh.getTitleNormalized(), fresh.getStartsOn(), fresh.getCity()).orElse(fresh);
            if (event.getId() != null && untouchable.contains(event.getId())) {
                continue;
            }
            event.setEndsOn(fresh.getEndsOn());
            event.setStatus(fresh.getStatus());
            eventRepository.save(event);
        }
    }

    Event toEvent(DemoEvent spec, LocalDate today) {
        Event event = new Event();
        event.setTitle(spec.title());
        event.setTitleNormalized(EventExtractor.normalizeTitle(spec.title()));
        event.setCategory(spec.category());
        event.setStartsOn(today.plusDays(spec.startsInDays()));
        event.setEndsOn(today.plusDays(spec.startsInDays() + spec.days() - 1L));
        event.setCity(spec.city());
        venueCatalog.locate(spec.venue(), spec.city()).ifPresent(location -> {
            event.setVenueName(location.venueName());
            event.setLatitude(location.latitude());
            event.setLongitude(location.longitude());
            event.setVenueApproximate(location.approximate());
        });
        event.setExpectedAttendance(spec.attendance());
        event.setAudienceScope(spec.scope());
        event.setPopularity(spec.popularity());
        event.setPopularityReason(spec.reason());
        event.setSourceName("demo data");
        event.setStatus(spec.status());
        event.setDemo(true);
        return event;
    }
}
