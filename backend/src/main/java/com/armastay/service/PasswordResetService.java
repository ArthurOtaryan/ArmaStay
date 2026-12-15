package com.armastay.service;

import com.armastay.config.AuthAttemptLimiter;
import com.armastay.entity.PasswordResetCode;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.PasswordResetCodeRepository;
import com.armastay.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.armastay.utils.LogPrivacy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    public static final String INVALID_CODE = "Invalid or expired reset code";
    public static final int MAX_ATTEMPTS = 5;

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final Duration CODE_TTL = Duration.ofMinutes(15);
    private static final Duration SEND_WINDOW = Duration.ofMinutes(15);
    private static final int MAX_SENDS = 5;
    private static final int MIN_PASSWORD_LENGTH = 8;
    /** Wrong codes allowed from one IP per window, across all emails. */
    private static final int MAX_WRONG_CODES_PER_IP = 20;
    private static final Duration IP_WINDOW = Duration.ofMinutes(15);

    private final UserRepository userRepository;
    private final PasswordResetCodeRepository passwordResetCodeRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final AuthAttemptLimiter authAttemptLimiter;

    private final SecureRandom random = new SecureRandom();

    @Transactional
    public void sendResetCode(String email) {
        String normalized = normalize(email);
        if (normalized.isEmpty()) {
            throw new OurException("Email is required", 400);
        }
        if (authAttemptLimiter.isBlocked(sendKey(normalized), MAX_SENDS, SEND_WINDOW)) {
            throw new OurException("Try again later", 429);
        }
        authAttemptLimiter.record(sendKey(normalized), SEND_WINDOW);

        Optional<User> user = userRepository.findByEmail(normalized);
        if (user.isEmpty()) {
            return;
        }

        String resetCode = generateResetCode();
        PasswordResetCode stored = passwordResetCodeRepository.findByEmail(normalized)
                .orElseGet(PasswordResetCode::new);
        stored.setEmail(normalized);
        stored.setCodeHash(passwordEncoder.encode(resetCode));
        stored.setExpiresAt(LocalDateTime.now().plus(CODE_TTL));
        stored.setAttempts(0);
        passwordResetCodeRepository.save(stored);

        try {
            emailService.sendPasswordResetEmail(normalized, resetCode);
        } catch (RuntimeException e) {
            log.error("Failed to send password reset email for {}", LogPrivacy.maskEmail(normalized));
        }
    }

    // A wrong code throws OurException; the attempt count must still be committed.
    @Transactional(noRollbackFor = OurException.class)
    public void verifyResetCode(String email, String code) {
        verifyResetCode(email, code, null);
    }

    @Transactional(noRollbackFor = OurException.class)
    public void verifyResetCode(String email, String code, String clientIp) {
        matchCodeFromIp(normalize(email), code, clientIp);
    }

    @Transactional(noRollbackFor = OurException.class)
    public void resetPassword(String email, String code, String newPassword) {
        resetPassword(email, code, newPassword, null);
    }

    @Transactional(noRollbackFor = OurException.class)
    public void resetPassword(String email, String code, String newPassword, String clientIp) {
        if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new OurException("Password must be at least 8 characters", 400);
        }
        String normalized = normalize(email);
        matchCodeFromIp(normalized, code, clientIp);

        User user = userRepository.findByEmail(normalized)
                .orElseThrow(() -> new OurException(INVALID_CODE, 400));
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        passwordResetCodeRepository.deleteByEmail(normalized);
    }

    private void matchCodeFromIp(String email, String code, String clientIp) {
        String ipKey = clientIp == null || clientIp.isBlank() ? null : "reset-ip:" + clientIp;
        if (ipKey != null && authAttemptLimiter.isBlocked(ipKey, MAX_WRONG_CODES_PER_IP, IP_WINDOW)) {
            throw new OurException("Try again later", 429);
        }
        try {
            matchCode(email, code);
        } catch (OurException wrongCode) {
            if (ipKey != null) {
                authAttemptLimiter.record(ipKey, IP_WINDOW);
            }
            throw wrongCode;
        }
    }

    private void matchCode(String email, String code) {
        if (email.isEmpty() || code == null || code.isBlank()) {
            throw new OurException(INVALID_CODE, 400);
        }
        PasswordResetCode stored = passwordResetCodeRepository.findByEmail(email)
                .orElseThrow(() -> new OurException(INVALID_CODE, 400));
        if (stored.getExpiresAt() == null || LocalDateTime.now().isAfter(stored.getExpiresAt())) {
            passwordResetCodeRepository.delete(stored);
            throw new OurException(INVALID_CODE, 400);
        }
        if (stored.getAttempts() >= MAX_ATTEMPTS) {
            passwordResetCodeRepository.delete(stored);
            throw new OurException(INVALID_CODE, 400);
        }
        if (!passwordEncoder.matches(code.trim(), stored.getCodeHash())) {
            stored.setAttempts(stored.getAttempts() + 1);
            if (stored.getAttempts() >= MAX_ATTEMPTS) {
                passwordResetCodeRepository.delete(stored);
            } else {
                passwordResetCodeRepository.save(stored);
            }
            throw new OurException(INVALID_CODE, 400);
        }
    }

    private String generateResetCode() {
        int code = 100000 + random.nextInt(900000);
        return String.valueOf(code);
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim();
    }

    private static String sendKey(String email) {
        return "reset:" + email.toLowerCase();
    }
}
