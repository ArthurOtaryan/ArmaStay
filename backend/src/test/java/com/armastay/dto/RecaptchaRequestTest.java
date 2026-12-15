package com.armastay.dto;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RecaptchaRequestTest {

    @Test
    void testDefaultConstructor() {
        RecaptchaRequest recaptchaRequest = new RecaptchaRequest();
        assertNull(recaptchaRequest.getToken());
    }

    @Test
    void testSettersAndGetters() {
        RecaptchaRequest recaptchaRequest = new RecaptchaRequest();
        recaptchaRequest.setToken("test-token-123");
        assertEquals("test-token-123", recaptchaRequest.getToken());
    }

    @Test
    void testEqualsAndHashCode() {
        RecaptchaRequest request1 = new RecaptchaRequest();
        request1.setToken("test-token-123");

        RecaptchaRequest request2 = new RecaptchaRequest();
        request2.setToken("test-token-123");

        RecaptchaRequest request3 = new RecaptchaRequest();
        request3.setToken("different-token");

        assertEquals(request1, request2);
        assertNotEquals(request1, request3);
        assertEquals(request1.hashCode(), request2.hashCode());
        assertNotEquals(request1.hashCode(), request3.hashCode());
    }

    @Test
    void testToString() {
        RecaptchaRequest recaptchaRequest = new RecaptchaRequest();
        recaptchaRequest.setToken("test-token-123");
        
        String expected = "RecaptchaRequest(token=test-token-123)";
        assertEquals(expected, recaptchaRequest.toString());
    }
} 