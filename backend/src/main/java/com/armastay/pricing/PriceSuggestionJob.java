package com.armastay.pricing;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Daily recompute of host price suggestions (events.pricing.enabled); admins can also run it by hand. */
@Component
public class PriceSuggestionJob {

    private final PriceSuggestionService service;
    private final boolean enabled;

    public PriceSuggestionJob(PriceSuggestionService service, @Value("${events.pricing.enabled:true}") boolean enabled) {
        this.service = service;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${events.pricing.cron:0 0 5 * * *}", zone = "Asia/Yerevan")
    public void scheduledRun() {
        if (enabled) {
            service.run();
        }
    }
}
