package com.armastay.service;

import com.armastay.exception.OurException;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A wrong reset code throws OurException after bumping the attempt counter.
 * If that exception rolled the transaction back, the 5-attempt limit would never stick
 * and the 6-digit code could be brute-forced.
 */
class PasswordResetServiceTransactionTest {

    @Test
    void verifyResetCode_keepsAttemptCountWhenCodeIsWrong() throws NoSuchMethodException {
        assertNoRollbackForOurException("verifyResetCode", String.class, String.class);
    }

    @Test
    void resetPassword_keepsAttemptCountWhenCodeIsWrong() throws NoSuchMethodException {
        assertNoRollbackForOurException("resetPassword", String.class, String.class, String.class);
    }

    private static void assertNoRollbackForOurException(String method, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Transactional transactional = PasswordResetService.class
                .getMethod(method, parameterTypes)
                .getAnnotation(Transactional.class);
        assertNotNull(transactional, method + " must be transactional");
        assertTrue(Arrays.asList(transactional.noRollbackFor()).contains(OurException.class),
                method + " must not roll back on OurException");
    }
}
