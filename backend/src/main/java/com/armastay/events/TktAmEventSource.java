package com.armastay.events;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Concert listings from tkt.am. Checked 2026-11-11: robots.txt is "User-agent: * / Disallow:" (everything
 * allowed) and the site shows no terms that forbid reading public pages. One listing page, then up to
 * {@code maxPages} event pages with a pause between requests.
 */
@Component
public class TktAmEventSource implements EventSource {

    private static final Logger log = LoggerFactory.getLogger(TktAmEventSource.class);

    private final PageFetcher pageFetcher;
    private final String listingUrl;
    private final int maxPages;
    private final long delayMs;

    public TktAmEventSource(
            PageFetcher pageFetcher,
            @Value("${events.tkt.listing-url:https://www.tkt.am/en/concerts/gid/2}") String listingUrl,
            @Value("${events.tkt.max-pages:20}") int maxPages,
            @Value("${events.tkt.delay-ms:2000}") long delayMs
    ) {
        this.pageFetcher = pageFetcher;
        this.listingUrl = listingUrl;
        this.maxPages = maxPages;
        this.delayMs = delayMs;
    }

    @Override
    public String name() {
        return "tkt.am";
    }

    @Override
    public List<RawEventPage> fetch() {
        List<RawEventPage> pages = new ArrayList<>();
        try {
            for (String url : eventLinks(pageFetcher.document(listingUrl))) {
                pause();
                try {
                    Document page = pageFetcher.document(url);
                    pages.add(new RawEventPage(url, PageFetcher.text(page)));
                } catch (Exception exception) {
                    log.warn("tkt.am page skipped: {} ({})", url, exception.getMessage());
                }
            }
        } catch (Exception exception) {
            log.warn("tkt.am listing could not be read: {}", exception.getMessage());
        }
        return pages;
    }

    /** Event pages linked from the listing (".../eid/<id>"), first {@code maxPages}, no duplicates. */
    List<String> eventLinks(Document listing) {
        Set<String> links = new LinkedHashSet<>();
        for (Element link : listing.select("a[href*=/eid/]")) {
            String href = link.absUrl("href");
            if (href.startsWith("https://www.tkt.am/") && !href.contains("/group/")) {
                links.add(href);
            }
            if (links.size() >= maxPages) {
                break;
            }
        }
        return List.copyOf(links);
    }

    private void pause() {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
