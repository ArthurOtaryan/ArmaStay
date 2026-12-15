package com.armastay.trust;

import com.armastay.entity.BookingSignal;
import com.armastay.repository.BookingSignalRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Stores the salted hashes of a booking (TRU-1): IP and browser of the request that created it, the card after a
 * successful payment. Called after the booking has been committed, in its own transaction, and never throws: a booking
 * or a payment must not fail because of statistics.
 */
@Service
public class BookingSignalService {

    private static final Logger log = LoggerFactory.getLogger(BookingSignalService.class);

    private final BookingSignalRepository repository;
    private final SignalHasher hasher;
    private final TrustProperties properties;
    private final TransactionTemplate ownTransaction;
    private final Clock clock;

    public BookingSignalService(BookingSignalRepository repository, SignalHasher hasher, TrustProperties properties,
                                PlatformTransactionManager transactionManager, Clock clock) {
        this.repository = repository;
        this.hasher = hasher;
        this.properties = properties;
        this.ownTransaction = new TransactionTemplate(transactionManager);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        if (properties.isEnabled() && !hasher.ready()) {
            log.warn("Review trust: TRUST_HASH_SALT is missing or shorter than {} characters, so booking signals are not "
                    + "collected. Reviews are still weighted by account age, stays and competition.", SignalHasher.MIN_SALT);
        }
    }

    /** IP and browser of the current web request; nothing outside a request (jobs, seeders). */
    public void onBookingCreated(Long bookingId) {
        if (bookingId == null || !hasher.ready()
                || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return;
        }
        HttpServletRequest request = attributes.getRequest();
        String ip = hasher.hash("ip", request.getRemoteAddr());
        String agent = Objects.toString(request.getHeader("User-Agent"), "");
        String language = Objects.toString(request.getHeader("Accept-Language"), "");
        String device = agent.isBlank() ? null : hasher.hash("device", agent + "|" + language);
        save(bookingId, signal -> {
            signal.setIpHash(ip);
            signal.setDeviceHash(device);
        });
    }

    /** The card fingerprint Stripe gives (not the card number); null without Stripe data. */
    public void onPaid(Long bookingId, String cardFingerprint) {
        String card = hasher.hash("card", cardFingerprint);
        if (bookingId != null && card != null) {
            save(bookingId, signal -> signal.setCardFingerprint(card));
        }
    }

    private void save(Long bookingId, Consumer<BookingSignal> change) {
        try {
            ownTransaction.executeWithoutResult(status -> {
                BookingSignal signal = repository.findById(bookingId).orElseGet(() -> {
                    BookingSignal fresh = new BookingSignal();
                    fresh.setBookingId(bookingId);
                    fresh.setCreatedAt(LocalDateTime.now(clock));
                    return fresh;
                });
                change.accept(signal);
                repository.save(signal);
            });
        } catch (RuntimeException exception) {
            // Class name only: a database message could contain the values.
            log.warn("Signals of booking {} were not stored: {}", bookingId, exception.getClass().getSimpleName());
        }
    }

    /** Daily: personal data older than the retention period goes away, also when the feature is off. */
    @Scheduled(cron = "${trust.retention-cron:0 40 4 * * *}", zone = "Asia/Yerevan")
    public void deleteExpired() {
        Integer deleted = ownTransaction.execute(status ->
                repository.deleteOlderThan(LocalDateTime.now(clock).minusDays(Math.max(1, properties.getRetentionDays()))));
        if (deleted != null && deleted > 0) {
            log.info("Review trust: {} booking signals older than {} days deleted", deleted, properties.getRetentionDays());
        }
    }
}
