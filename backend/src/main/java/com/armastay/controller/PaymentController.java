package com.armastay.controller;

import com.armastay.dto.PaymentIntentRequest;
import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IBookingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api")
public class PaymentController {

    @Autowired
    private IBookingService bookingService;
    @Autowired
    private AuthenticatedUserResolver authenticatedUserResolver;

    @PostMapping("/payment-intent")
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('USER')")
    public ResponseEntity<Response> createPaymentIntent(@RequestBody PaymentIntentRequest request) {
        try {
            User user = authenticatedUserResolver.requireCurrentUser();
            Response response = bookingService.createCheckout(user.getId(), request);
            int status = response.getStatusCode() == 0 ? 200 : response.getStatusCode();
            return ResponseEntity.status(status).body(response);
        } catch (OurException e) {
            Response response = new Response();
            response.setStatusCode(401);
            response.setMessage(e.getMessage());
            return ResponseEntity.status(401).body(response);
        }
    }
}
