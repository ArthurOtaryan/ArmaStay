package com.armastay.exception;

import com.armastay.dto.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(OurException.class)
    public ResponseEntity<Response> ourException(OurException exception) {
        int status = exception.getStatusCode() > 0 ? exception.getStatusCode() : 400;
        return ResponseEntity.status(status).body(new Response(status, exception.getMessage()));
    }

    /** Google reCAPTCHA unreachable: say so instead of a bare 500. */
    @ExceptionHandler(RecaptchaException.class)
    public ResponseEntity<Response> recaptchaUnavailable(RecaptchaException exception) {
        log.warn("reCAPTCHA verification unavailable: {}", exception.getMessage());
        return ResponseEntity.status(503)
                .body(new Response(503, "Captcha check is unavailable. Please try again in a moment."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Response> illegalArgument(IllegalArgumentException exception) {
        log.warn("Rejected request: {}", exception.getMessage());
        String message = exception.getMessage() == null || exception.getMessage().isBlank()
                ? "Invalid request"
                : exception.getMessage();
        return ResponseEntity.badRequest().body(new Response(400, message));
    }
}
