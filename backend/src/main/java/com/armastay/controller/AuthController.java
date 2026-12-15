package com.armastay.controller;

import com.armastay.security.AuthCookie;
import org.springframework.http.HttpHeaders;

import com.armastay.dto.LoginRequest;
import com.armastay.dto.RegisterRequest;
import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IUserService;
import com.armastay.service.RecaptchaService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    @Autowired
    private IUserService userService;
    
    @Autowired
    private RecaptchaService recaptchaService;

    @Autowired
    private AuthenticatedUserResolver authenticatedUserResolver;

    @Autowired(required = false)
    private AuthCookie authCookie;

    @PostMapping("/register")
    public ResponseEntity<Response> register(@RequestBody RegisterRequest request) {
        String captchaToken = request == null ? null : request.getCaptchaToken();
        if (!recaptchaService.verifyRecaptcha(captchaToken)) {
            return ResponseEntity.badRequest()
                .body(new Response(400, "Invalid reCAPTCHA verification", null));
        }

        Response response = userService.register(request.toNewUser());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<Response> login(@RequestBody LoginRequest loginRequest, HttpServletRequest request) {
        Response response = userService.login(loginRequest, request == null ? null : request.getRemoteAddr());
        ResponseEntity.BodyBuilder reply = ResponseEntity.status(response.getStatusCode());
        if (authCookie != null && response.getStatusCode() == 200 && response.getToken() != null) {
            reply.header(HttpHeaders.SET_COOKIE, authCookie.issue(response.getToken()));
        }
        return reply.body(response);
    }

    @PostMapping("/logout")
    public ResponseEntity<Response> logout() {
        try {
            User user = authenticatedUserResolver.requireCurrentUser();
            Response response = userService.logout(user.getEmail());
            return clearingCookie(ResponseEntity.status(response.getStatusCode())).body(response);
        } catch (OurException e) {
            return clearingCookie(ResponseEntity.status(401)).body(new Response(401, e.getMessage()));
        }
    }

    /** Logging out always drops the browser's session cookie, even when the session had already ended. */
    private ResponseEntity.BodyBuilder clearingCookie(ResponseEntity.BodyBuilder reply) {
        return authCookie == null ? reply : reply.header(HttpHeaders.SET_COOKIE, authCookie.clear());
    }
}
