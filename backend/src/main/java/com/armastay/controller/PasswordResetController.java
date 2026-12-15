package com.armastay.controller;

import com.armastay.dto.ForgotPasswordRequest;
import com.armastay.dto.ResetPasswordRequest;
import com.armastay.dto.VerifyCodeRequest;
import com.armastay.exception.OurException;
import com.armastay.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class PasswordResetController {

    static final String RESET_SENT = "If an account exists for this email, a reset code has been sent";

    private final PasswordResetService passwordResetService;

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestBody ForgotPasswordRequest request) {
        try {
            String email = request == null ? null : request.getEmail();
            passwordResetService.sendResetCode(email);
            return ResponseEntity.ok(body(200, RESET_SENT));
        } catch (OurException e) {
            return ResponseEntity.status(e.getStatusCode()).body(body(e.getStatusCode(), e.getMessage()));
        }
    }

    @PostMapping("/verify-reset-code")
    public ResponseEntity<?> verifyResetCode(@RequestBody VerifyCodeRequest request, HttpServletRequest http) {
        try {
            passwordResetService.verifyResetCode(
                    request == null ? null : request.getEmail(),
                    request == null ? null : request.getCode(),
                    clientIp(http)
            );
            return ResponseEntity.ok(body(200, "Code verified successfully"));
        } catch (OurException e) {
            return ResponseEntity.status(e.getStatusCode()).body(body(e.getStatusCode(), e.getMessage()));
        }
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        try {
            passwordResetService.resetPassword(
                    request == null ? null : request.getEmail(),
                    request == null ? null : request.getCode(),
                    request == null ? null : request.getNewPassword(),
                    clientIp(http)
            );
            return ResponseEntity.ok(body(200, "Password reset successfully"));
        } catch (OurException e) {
            return ResponseEntity.status(e.getStatusCode()).body(body(e.getStatusCode(), e.getMessage()));
        }
    }

    private static String clientIp(HttpServletRequest http) {
        return http == null ? null : http.getRemoteAddr();
    }

    private static Map<String, Object> body(int status, String message) {
        Map<String, Object> response = new HashMap<>();
        response.put("statusCode", status);
        response.put("message", message);
        return response;
    }
}
