package com.armastay.db;

import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.PasswordResetCodeRepository;
import com.armastay.service.PasswordResetService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The finding S-02 needs a real transaction to show: a wrong code throws, and the
 * attempt counter must still be committed. Mocked repositories cannot prove that.
 */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class PasswordResetDbTest extends MySqlDbTestBase {

    @Autowired
    private PasswordResetService passwordResetService;

    @Autowired
    private PasswordResetCodeRepository passwordResetCodeRepository;

    @Test
    void wrongCodesAreCountedAndTheFifthDeletesTheCode() {
        User user = guest("reset");
        passwordResetService.sendResetCode(user.getEmail());

        // "1" can never match a 6-digit code.
        for (int attempt = 1; attempt <= 4; attempt++) {
            assertThrows(OurException.class, () -> passwordResetService.verifyResetCode(user.getEmail(), "1"));
            assertEquals(attempt, passwordResetCodeRepository.findByEmail(user.getEmail()).orElseThrow().getAttempts(),
                    "attempt " + attempt + " must survive the exception");
        }
        assertThrows(OurException.class, () -> passwordResetService.verifyResetCode(user.getEmail(), "1"));
        assertTrue(passwordResetCodeRepository.findByEmail(user.getEmail()).isEmpty(),
                "after 5 wrong codes the code is gone, so further guessing is useless");
    }
}
