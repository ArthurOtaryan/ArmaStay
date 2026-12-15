package com.armastay.controller;

import com.armastay.dto.LoginRequest;
import com.armastay.dto.RegisterRequest;
import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.service.interfaces.IUserService;
import com.armastay.service.RecaptchaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private IUserService userService;

    @Mock
    private RecaptchaService recaptchaService;

    @InjectMocks
    private AuthController authController;

    private RegisterRequest testUser;
    private LoginRequest testLoginRequest;
    private Response successResponse;
    private Response errorResponse;

    @BeforeEach
    void setUp() {
        testUser = new RegisterRequest();
        testUser.setEmail("test@example.com");
        testUser.setPassword("password123");
        testUser.setFirstName("Test");
        testUser.setLastName("User");
        testUser.setCountryCode("+1");
        testUser.setPhoneNumber("1234567890");
        testUser.setCaptchaToken("valid_captcha_token");

        testLoginRequest = new LoginRequest();
        testLoginRequest.setEmail("test@example.com");
        testLoginRequest.setPassword("password123");

        successResponse = new Response(200, "Success", null);
        errorResponse = new Response(400, "Error", null);
    }

    @Test
    void register_Success() {
        // Arrange
        when(recaptchaService.verifyRecaptcha(anyString())).thenReturn(true);
        when(userService.register(any(User.class))).thenReturn(successResponse);

        // Act
        ResponseEntity<Response> response = authController.register(testUser);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(recaptchaService).verifyRecaptcha(testUser.getCaptchaToken());
        verify(userService).register(any(User.class));
    }

    @Test
    void register_InvalidRecaptcha() {
        // Arrange
        when(recaptchaService.verifyRecaptcha(anyString())).thenReturn(false);

        // Act
        ResponseEntity<Response> response = authController.register(testUser);

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().getStatusCode());
        assertEquals("Invalid reCAPTCHA verification", response.getBody().getMessage());
        verify(recaptchaService).verifyRecaptcha(testUser.getCaptchaToken());
        verify(userService, never()).register(any(User.class));
    }

    @Test
    void register_UserServiceError() {
        // Arrange
        when(recaptchaService.verifyRecaptcha(anyString())).thenReturn(true);
        when(userService.register(any(User.class))).thenReturn(errorResponse);

        // Act
        ResponseEntity<Response> response = authController.register(testUser);

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(errorResponse, response.getBody());
        verify(recaptchaService).verifyRecaptcha(testUser.getCaptchaToken());
        verify(userService).register(any(User.class));
    }

    @Test
    void login_Success() {
        // Arrange
        when(userService.login(any(LoginRequest.class), eq("203.0.113.7"))).thenReturn(successResponse);

        // Act
        ResponseEntity<Response> response = authController.login(testLoginRequest, clientRequest());

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(userService).login(testLoginRequest, "203.0.113.7");
    }

    @Test
    void login_Error() {
        // Arrange
        when(userService.login(any(LoginRequest.class), eq("203.0.113.7"))).thenReturn(errorResponse);

        // Act
        ResponseEntity<Response> response = authController.login(testLoginRequest, clientRequest());

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(errorResponse, response.getBody());
        verify(userService).login(testLoginRequest, "203.0.113.7");
    }

    @Test
    void login_SetsHttpOnlySessionCookie() {
        org.springframework.test.util.ReflectionTestUtils.setField(authController, "authCookie",
                new com.armastay.security.AuthCookie(false, 60_000L));
        Response ok = new Response(200, "successful", null);
        ok.setToken("jwt.token.value");
        when(userService.login(any(LoginRequest.class), eq("203.0.113.7"))).thenReturn(ok);

        ResponseEntity<Response> response = authController.login(testLoginRequest, clientRequest());

        String cookie = response.getHeaders().getFirst(org.springframework.http.HttpHeaders.SET_COOKIE);
        org.junit.jupiter.api.Assertions.assertNotNull(cookie);
        org.junit.jupiter.api.Assertions.assertTrue(cookie.contains("jwt.token.value") && cookie.contains("HttpOnly"));
    }

    private static org.springframework.mock.web.MockHttpServletRequest clientRequest() {
        org.springframework.mock.web.MockHttpServletRequest request = new org.springframework.mock.web.MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.7");
        return request;
    }
}
