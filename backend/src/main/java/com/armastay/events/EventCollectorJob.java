package com.armastay.events;

import com.armastay.ai.client.LlmException;
import com.armastay.entity.Event;
import com.armastay.service.interfaces.IEventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Once a day: read every {@link EventSource}, extract events, save them as PENDING_REVIEW
 * (a duplicate updates the existing event). Off unless events.collector.enabled=true.
 */
@Component
public class EventCollectorJob {

    private static final Logger log = LoggerFactory.getLogger(EventCollectorJob.class);

    private final List<EventSource> sources;
    private final EventExtractor eventExtractor;
    private final IEventService eventService;
    private final boolean enabled;

    public EventCollectorJob(
            List<EventSource> sources,
            EventExtractor eventExtractor,
            IEventService eventService,
            @Value("${events.collector.enabled:false}") boolean enabled
    ) {
        this.sources = sources;
        this.eventExtractor = eventExtractor;
        this.eventService = eventService;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${events.collector.cron:0 30 4 * * *}", zone = "Asia/Yerevan")
    public void scheduledRun() {
        if (enabled) {
            collect();
        }
    }

    /** Runs every source now; returns counters (pages, extracted, saved, dropped by reason). */
    public Map<String, Object> collect() {
        Map<String, Object> totals = new LinkedHashMap<>();
        int pages = 0;
        int extracted = 0;
        int saved = 0;
        Map<String, Integer> dropped = new LinkedHashMap<>();
        int missing = 0;
        for (EventSource source : sources) {
            java.util.Set<Long> seen = new java.util.HashSet<>();
            int failedPages = 0;
            int sourcePages = 0;
            for (EventSource.RawEventPage page : source.fetch()) {
                pages++;
                sourcePages++;
                try {
                    EventExtractor.Report report = eventExtractor.extract(page.text(), page.url(), source.name());
                    extracted += report.extracted();
                    report.rejected().forEach((reason, count) -> dropped.merge(reason, count, Integer::sum));
                    for (Event event : report.events()) {
                        Event stored = eventService.upsert(event);
                        if (stored != null && stored.getId() != null) {
                            seen.add(stored.getId());
                        }
                        saved++;
                    }
                } catch (LlmException exception) {
                    failedPages++;
                    dropped.merge("llm_" + exception.getFailureType().name().toLowerCase(), 1, Integer::sum);
                } catch (RuntimeException exception) {
                    failedPages++;
                    log.warn("Event page {} skipped: {}", page.url(), exception.getMessage());
                    dropped.merge("error", 1, Integer::sum);
                }
            }
            // Only a complete, working read may say "not seen any more": a source that failed or gave nothing proves nothing.
            if (sourcePages > 0 && failedPages == 0 && !seen.isEmpty()) {
                missing += eventService.flagMissingFromSource(source.name(), seen);
            }
        }
        totals.put("missingFromSource", missing);
        totals.put("pages", pages);
        totals.put("extracted", extracted);
        totals.put("saved", saved);
        totals.put("dropped", dropped);
        log.info("Event collector finished: {}", totals);
        return totals;
    }
}
