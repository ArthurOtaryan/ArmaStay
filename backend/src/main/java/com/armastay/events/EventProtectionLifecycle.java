package com.armastay.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * When protected bookings react: after an admin's cancellation is committed (in the background, the admin page does not
 * wait), and daily — offers past their deadline are refunded by default and failed refunds are retried.
 */
@Component
public class EventProtectionLifecycle {

    private static final Logger log = LoggerFactory.getLogger(EventProtectionLifecycle.class);

    private final EventProtectionService protectionService;
    private final boolean jobEnabled;

    public EventProtectionLifecycle(EventProtectionService protectionService,
                                    @Value("${events.protection.job.enabled:true}") boolean jobEnabled) {
        this.protectionService = protectionService;
        this.jobEnabled = jobEnabled;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEventCancelled(EventCancelledEvent event) {
        try {
            protectionService.onEventCancelled(event.eventId());
        } catch (RuntimeException exception) {
            log.error("Event protection after cancelling event {} failed: {}", event.eventId(), exception.getMessage(), exception);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEventRescheduled(EventRescheduledEvent event) {
        try {
            protectionService.onEventRescheduled(event.eventId(), event.previousStartsOn());
        } catch (RuntimeException exception) {
            log.error("Event protection after rescheduling event {} failed: {}", event.eventId(), exception.getMessage(), exception);
        }
    }

    @Scheduled(cron = "${events.protection.cron:0 45 5 * * *}", zone = "Asia/Yerevan")
    public void daily() {
        if (jobEnabled) {
            int handled = protectionService.processDue();
            if (handled > 0) {
                log.info("Event protection: {} due or failed cases handled", handled);
            }
        }
    }
}
