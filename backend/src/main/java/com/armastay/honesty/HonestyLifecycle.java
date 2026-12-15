package com.armastay.honesty;

import com.armastay.reviews.ReviewsChangedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * When honesty is recomputed: after a review is added, edited or deleted, and after an admin approves a listing
 * (new or edited description) or edits an approved listing's description directly — in the background after the commit. Daily, drafts whose host grace period
 * is over are published (honesty.publish-job.enabled).
 */
@Component
public class HonestyLifecycle {

    private static final Logger log = LoggerFactory.getLogger(HonestyLifecycle.class);

    private final HonestyReportService reportService;
    private final boolean publishJobEnabled;

    public HonestyLifecycle(HonestyReportService reportService,
                            @Value("${honesty.publish-job.enabled:true}") boolean publishJobEnabled) {
        this.reportService = reportService;
        this.publishJobEnabled = publishJobEnabled;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReviewsChanged(ReviewsChangedEvent event) {
        recompute(event == null ? null : event.roomId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onListingApproved(ListingApprovedEvent event) {
        recompute(event == null ? null : event.roomId());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDescriptionChanged(ListingDescriptionChangedEvent event) {
        recompute(event == null ? null : event.roomId());
    }

    @Scheduled(cron = "${honesty.publish-cron:0 15 5 * * *}", zone = "Asia/Yerevan")
    public void publishDue() {
        if (publishJobEnabled) {
            int published = reportService.publishDue();
            if (published > 0) {
                log.info("Honesty reports published after the host grace period: {}", published);
            }
        }
    }

    private void recompute(Long roomId) {
        if (roomId == null) {
            return;
        }
        try {
            reportService.recompute(roomId, 0);
        } catch (RuntimeException exception) {
            log.warn("Honesty recompute for room {} failed: {}", roomId, exception.getMessage());
        }
    }
}
