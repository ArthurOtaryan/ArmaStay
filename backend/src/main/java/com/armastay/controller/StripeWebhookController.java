package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.payment.StripeWebhookVerifier;
import com.armastay.service.interfaces.IBookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stripe")
public class StripeWebhookController {

    private static final Logger log = LoggerFactory.getLogger(StripeWebhookController.class);

    private final StripeWebhookVerifier stripeWebhookVerifier;
    private final IBookingService bookingService;
    private com.armastay.routes.RoutePaymentService routePayments;

    public StripeWebhookController(StripeWebhookVerifier stripeWebhookVerifier, IBookingService bookingService) {
        this.stripeWebhookVerifier = stripeWebhookVerifier;
        this.bookingService = bookingService;
    }

    /** Route payments (RTE-5) pay a whole route; optional so the webhook works without the routes module. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setRoutePayments(com.armastay.routes.RoutePaymentService routePayments) {
        this.routePayments = routePayments;
    }

    @PostMapping("/webhook")
    public ResponseEntity<String> handle(
            @RequestBody String payload,
            @RequestHeader(value = "Stripe-Signature", required = false) String signature
    ) {
        if (!stripeWebhookVerifier.isConfigured()) {
            return ResponseEntity.status(503).body("webhook secret missing");
        }
        String paymentIntentId;
        try {
            paymentIntentId = stripeWebhookVerifier.succeededPaymentIntentId(payload, signature);
        } catch (IllegalArgumentException e) {
            log.warn("Rejected Stripe webhook: {}", e.getMessage());
            return ResponseEntity.badRequest().body("invalid signature");
        } catch (IllegalStateException e) {
            return ResponseEntity.status(503).body("webhook secret missing");
        }
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            return ResponseEntity.ok("ignored");
        }
        Response response = routePayments != null && routePayments.isRoutePayment(paymentIntentId)
                ? routePayments.confirmPaid(paymentIntentId, null)
                : bookingService.confirmPaidBooking(paymentIntentId, null);
        int status = response.getStatusCode() == 0 ? 200 : response.getStatusCode();
        if (status >= 500) {
            return ResponseEntity.status(status).body(response.getMessage());
        }
        return ResponseEntity.ok("ok");
    }
}
