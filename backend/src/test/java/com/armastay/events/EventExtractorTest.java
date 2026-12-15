package com.armastay.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.entity.AudienceScope;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventStatus;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EventExtractorTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private final Clock clock = Clock.fixed(LocalDate.of(2026, 11, 11).atStartOfDay(ZONE).toInstant(), ZONE);
    private final CityGeoCatalog catalog = new CityGeoCatalog();
    private final VenueCatalog venues = new VenueCatalog(catalog);

    @Test
    void keepsSourcedEventsWithVenueCoordinatesAndCountsTheDropped() throws Exception {
        LlmClient llm = mock(LlmClient.class);
        when(llm.structuredCompletion(anyList(), eq(EventExtractor.SCHEMA_NAME), any())).thenReturn(new ObjectMapper().readTree("""
                {"events":[
                 {"title":"Rock Night","category":"CONCERT","startsOn":"2026-11-28","endsOn":null,"city":"Ереван",
                  "venueName":"Спортивно-концертный комплекс им. Карена Демирчяна","expectedAttendance":null,
                  "audienceScope":"NATIONAL","popularity":4,"popularityReason":"Arena concert","confidence":0.92},
                 {"title":"Invented Gala","category":"CONCERT","startsOn":"2026-12-31","endsOn":null,"city":"Yerevan",
                  "venueName":null,"expectedAttendance":null,"audienceScope":"LOCAL","popularity":9,"popularityReason":null,"confidence":0.4},
                 {"title":"Small Show","category":"PARTY","startsOn":"2026-11-30","endsOn":null,"city":"Ijevan",
                  "venueName":"Club 9","expectedAttendance":120,"audienceScope":"LOCAL","popularity":1,"popularityReason":"club","confidence":1.7}
                ]}
                """));
        EventExtractor extractor = new EventExtractor(llm,
                new EventValidator(new CityAliasResolver(), catalog), venues, clock);

        EventExtractor.Report report = extractor.extract(
                "ROCK NIGHT 28.11.2026, СКК. Также 30 ноября концерт в Иджеване.", "https://example.am/e/1", "example.am");

        assertEquals(3, report.extracted());
        assertEquals(1, report.rejected().get(EventValidator.DATE_NOT_IN_SOURCE), "31 December is not in the text");
        assertEquals(2, report.events().size());

        Event rock = report.events().get(0);
        assertEquals("Yerevan", rock.getCity());
        assertEquals("Karen Demirchyan Sports and Concert Complex", rock.getVenueName());
        assertFalse(rock.isVenueApproximate());
        assertEquals(LocalDate.of(2026, 11, 28), rock.getEndsOn());
        assertEquals(AudienceScope.NATIONAL, rock.getAudienceScope());
        assertEquals(EventStatus.PENDING_REVIEW, rock.getStatus());
        assertTrue(rock.getSourceExcerpt().contains("28.11.2026"));
        assertEquals("rock night", rock.getTitleNormalized());

        Event small = report.events().get(1);
        assertEquals(EventCategory.OTHER, small.getCategory(), "unknown category falls back to OTHER");
        assertTrue(small.isVenueApproximate(), "venue not in the catalog: city centre");
        assertEquals(1.0, small.getExtractionConfidence().doubleValue());
    }

    @Test
    void tktListingGivesEventLinksOnceWithoutGroupPages() {
        TktAmEventSource source = new TktAmEventSource(new PageFetcher("test", 1000), "https://www.tkt.am/en", 2, 0);
        var listing = Jsoup.parse("""
                <a href="/en/a-28-nov-2026/eid/1">A</a><a href="/en/a-28-nov-2026/eid/1">A again</a>
                <a href="/en/tour/eid/2/group/1">tour</a><a href="/en/b/eid/3">B</a><a href="/en/c/eid/4">C</a>
                """, "https://www.tkt.am/en");

        List<String> links = source.eventLinks(listing);

        assertEquals(List.of("https://www.tkt.am/en/a-28-nov-2026/eid/1", "https://www.tkt.am/en/b/eid/3"), links);
    }

    @Test
    void privateAddressesCannotBeFetched() {
        assertThrowsIo("http://127.0.0.1:4040/admin");
        assertThrowsIo("file:///etc/passwd");
    }

    private static void assertThrowsIo(String url) {
        try {
            PageFetcher.requirePublicHttp(url);
        } catch (java.io.IOException expected) {
            return;
        }
        throw new AssertionError("should refuse " + url);
    }
}
