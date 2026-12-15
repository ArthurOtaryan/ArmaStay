package com.armastay.repository;

import com.armastay.entity.AuthAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface AuthAttemptRepository extends JpaRepository<AuthAttempt, Long> {

    long countByAttemptKeyAndAttemptedAtAfter(String attemptKey, Instant attemptedAt);

    void deleteByAttemptKey(String attemptKey);

    void deleteByAttemptedAtBefore(Instant attemptedAt);
}
