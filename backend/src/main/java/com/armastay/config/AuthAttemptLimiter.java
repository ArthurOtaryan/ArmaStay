package com.armastay.config;

import com.armastay.entity.AuthAttempt;
import com.armastay.repository.AuthAttemptRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Component
public class AuthAttemptLimiter {

    private final AuthAttemptRepository authAttemptRepository;

    public AuthAttemptLimiter(AuthAttemptRepository authAttemptRepository) {
        this.authAttemptRepository = authAttemptRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public boolean isBlocked(String key, int max, Duration window) {
        if (key == null || key.isBlank() || max <= 0 || window == null) {
            return false;
        }
        long count = authAttemptRepository.countByAttemptKeyAndAttemptedAtAfter(key, cutoff(window));
        return count >= max;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String key, Duration window) {
        if (key == null || key.isBlank() || window == null) {
            return;
        }
        Instant now = Instant.now();
        authAttemptRepository.deleteByAttemptedAtBefore(now.minus(Duration.ofDays(1)));
        AuthAttempt attempt = new AuthAttempt();
        attempt.setAttemptKey(key);
        attempt.setAttemptedAt(now);
        authAttemptRepository.save(attempt);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void clear(String key) {
        if (key != null && !key.isBlank()) {
            authAttemptRepository.deleteByAttemptKey(key);
        }
    }

    private static Instant cutoff(Duration window) {
        return Instant.now().minus(window);
    }
}
