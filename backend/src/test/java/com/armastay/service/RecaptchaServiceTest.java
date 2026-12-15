package com.armastay.service;

import com.armastay.config.RecaptchaConfig;
import com.armastay.exception.RecaptchaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecaptchaServiceTest {

    @Mock
    private RecaptchaConfig recaptchaConfig;

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private RecaptchaService recaptchaService;

    private static final String TEST_SECRET_KEY = "test-secret-key";
    private static final String TEST_TOKEN = "test-token";

    @BeforeEach
    void setUp() {
        when(recaptchaConfig.getSecretKey()).thenReturn(TEST_SECRET_KEY);
    }

    @Test
    void verifyRecaptcha_SuccessfulVerification_ReturnsTrue() {
        // Arrange
        String token = "valid-token";
        RecaptchaService.RecaptchaResponse response = new RecaptchaService.RecaptchaResponse();
        response.setSuccess(true);

        when(restTemplate.postForObject(
            eq(RecaptchaService.RECAPTCHA_VERIFY_URL),
            any(HttpEntity.class),
            eq(RecaptchaService.RecaptchaResponse.class)
        )).thenReturn(response);

        // Act
        boolean result = recaptchaService.verifyRecaptcha(token);

        // Assert
        assertTrue(result);
    }

    @Test
    void verifyRecaptcha_FailedVerification_ReturnsFalse() {
        // Arrange
        String token = "invalid-token";
        RecaptchaService.RecaptchaResponse response = new RecaptchaService.RecaptchaResponse();
        response.setSuccess(false);

        when(restTemplate.postForObject(
            eq(RecaptchaService.RECAPTCHA_VERIFY_URL),
            any(HttpEntity.class),
            eq(RecaptchaService.RecaptchaResponse.class)
        )).thenReturn(response);

        // Act
        boolean result = recaptchaService.verifyRecaptcha(token);

        // Assert
        assertFalse(result);
    }

    @Test
    void verifyRecaptcha_NullResponse_ReturnsFalse() {
        // Arrange
        String token = "test-token";

        when(restTemplate.postForObject(
            eq(RecaptchaService.RECAPTCHA_VERIFY_URL),
            any(HttpEntity.class),
            eq(RecaptchaService.RecaptchaResponse.class)
        )).thenReturn(null);

        // Act
        boolean result = recaptchaService.verifyRecaptcha(token);

        // Assert
        assertFalse(result);
    }

    @Test
    void verifyRecaptcha_ExceptionThrown_ThrowsRecaptchaException() {
        // Arrange
        String token = "test-token";

        when(restTemplate.postForObject(
            eq(RecaptchaService.RECAPTCHA_VERIFY_URL),
            any(HttpEntity.class),
            eq(RecaptchaService.RecaptchaResponse.class)
        )).thenThrow(new RuntimeException("API Error"));

        // Act & Assert
        assertThrows(RecaptchaException.class, () -> recaptchaService.verifyRecaptcha(token));
    }

    @Test
    void verifyRecaptcha_RequestContainsCorrectParameters() {
        // Arrange
        RecaptchaService.RecaptchaResponse mockResponse = new RecaptchaService.RecaptchaResponse();
        mockResponse.setSuccess(true);
        
        when(restTemplate.postForObject(
            eq(RecaptchaService.RECAPTCHA_VERIFY_URL),
            any(HttpEntity.class),
            eq(RecaptchaService.RecaptchaResponse.class)
        )).thenReturn(mockResponse);

        // Act
        recaptchaService.verifyRecaptcha(TEST_TOKEN);

        // Assert
        verify(restTemplate).postForObject(
            eq(RecaptchaService.RECAPTCHA_VERIFY_URL),
            argThat((HttpEntity<MultiValueMap<String, String>> entity) -> {
                MultiValueMap<String, String> body = entity.getBody();
                HttpHeaders headers = entity.getHeaders();
                
                return body != null &&
                       body.getFirst("secret").equals(TEST_SECRET_KEY) &&
                       body.getFirst("response").equals(TEST_TOKEN) &&
                       headers.getContentType().equals(MediaType.APPLICATION_FORM_URLENCODED);
            }),
            eq(RecaptchaService.RecaptchaResponse.class)
        );
    }
} 