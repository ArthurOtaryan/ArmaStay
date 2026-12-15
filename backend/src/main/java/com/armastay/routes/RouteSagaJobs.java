package com.armastay.routes;

import com.armastay.service.interfaces.IRouteBookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Route housekeeping (RTE-4): at start-up, finish sagas a crash left half way; every minute, release routes whose
 * hold ran out without payment and sagas stuck for more than ten minutes. Switch off with ROUTES_JOBS_ENABLED=false.
 */
@Component
public class RouteSagaJobs {

    private static final Logger log = LoggerFactory.getLogger(RouteSagaJobs.class);
    private static final int STUCK_MINUTES = 10;

    private final RouteBookingSaga saga;
    private final IRouteBookingService routes;
    private final RoutePaymentService payments;
    private final Clock clock;
    private final boolean enabled;

    public RouteSagaJobs(RouteBookingSaga saga, IRouteBookingService routes, RoutePaymentService payments, Clock clock,
                         @Value("${routes.jobs.enabled:true}") boolean enabled) {
        this.saga = saga;
        this.routes = routes;
        this.payments = payments;
        this.clock = clock;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverOnStartup() {
        if (!enabled) {
            return;
        }
        int recovered = saga.recover(LocalDateTime.now(clock).plusSeconds(1));
        if (recovered > 0) {
            log.warn("Compensated {} route saga(s) left half way by the last run", recovered);
        }
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void sweep() {
        if (!enabled) {
            return;
        }
        int expired = routes.expireHolds() + payments.expirePaying();
        int stuck = saga.recover(LocalDateTime.now(clock).minusMinutes(STUCK_MINUTES));
        if (expired + stuck > 0) {
            log.info("Routes: {} expired hold(s) released, {} stuck saga(s) compensated", expired, stuck);
        }
    }
}
