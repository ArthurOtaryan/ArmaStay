package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.routes.RouteIntentExtractor;
import com.armastay.routes.RoutePlan;
import com.armastay.routes.RoutePlanner;
import com.armastay.routes.RouteRequest;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IRouteBookingService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** Route through Armenia in one booking (RTE): parse a described trip, plan variants, book the whole route. */
@RestController
@RequestMapping("/routes")
public class RouteController {

    private final RouteIntentExtractor extractor;
    private final RoutePlanner planner;
    private final boolean enabled;
    private IRouteBookingService bookings;
    private AuthenticatedUserResolver users;
    private com.armastay.routes.RoutePaymentService payments;
    private com.armastay.routes.RouteDemoTrap demoTrap;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setDemoTrap(com.armastay.routes.RouteDemoTrap demoTrap) {
        this.demoTrap = demoTrap;
    }

    public RouteController(RouteIntentExtractor extractor, RoutePlanner planner,
                           @Value("${routes.enabled:true}") boolean enabled) {
        this.extractor = extractor;
        this.planner = planner;
        this.enabled = enabled;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setBookingParts(IRouteBookingService bookings, AuthenticatedUserResolver users,
                         com.armastay.routes.RoutePaymentService payments) {
        this.bookings = bookings;
        this.users = users;
        this.payments = payments;
    }

    /** One payment for the whole held route (RTE-5). */
    @PostMapping("/{id}/pay")
    public ResponseEntity<Response> pay(@PathVariable Long id) {
        return answer(payments.pay(users.requireCurrentUser(), id));
    }

    public record ConfirmRequest(String paymentIntentId) {
    }

    /** The client reports a finished Stripe payment; the webhook does the same, whichever comes first wins. */
    @PostMapping("/{id}/confirm")
    public ResponseEntity<Response> confirm(@PathVariable Long id, @RequestBody(required = false) ConfirmRequest body) {
        if (body == null || body.paymentIntentId() == null) {
            return reply(400, "paymentIntentId is required", null);
        }
        return answer(payments.confirmPaid(body.paymentIntentId(), users.requireCurrentUser().getId()));
    }

    /** {@code legs}: the legs shown in the quote (optional), so a repeated click cannot cancel the next leg. */
    public record CancelRequest(com.armastay.routes.RoutePaymentService.CancelScope scope,
                                java.util.List<Integer> legs) {
    }

    /** What cancelling now would refund (whole route, first or last leg). */
    @PostMapping("/{id}/cancel-quote")
    public ResponseEntity<Response> cancelQuote(@PathVariable Long id, @RequestBody(required = false) CancelRequest body) {
        return answer(payments.cancellationQuote(users.requireCurrentUser(), id, body == null ? null : body.scope()));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<Response> cancel(@PathVariable Long id, @RequestBody(required = false) CancelRequest body) {
        return answer(payments.cancel(users.requireCurrentUser(), id, body == null ? null : body.scope(),
                body == null ? null : body.legs()));
    }

    /** Holds the chosen variant: every stay or none (RTE-4). Signed-in guests only. */
    @PostMapping("/book")
    public ResponseEntity<Response> book(@RequestBody(required = false) IRouteBookingService.BookRequest body) {
        if (!enabled) {
            return reply(404, "Routes are switched off", null);
        }
        return answer(bookings.book(users.requireCurrentUser(), body));
    }

    /** Dev demo tools (RTE-7): whether the rollback scene can be staged. Public, says nothing else. */
    @GetMapping("/demo")
    public ResponseEntity<Response> demo() {
        return reply(200, "successful", Map.of("takeMiddle", enabled && demoTrap != null && demoTrap.enabled()));
    }

    @GetMapping("/mine")
    public ResponseEntity<Response> mine() {
        return answer(bookings.myRoutes(users.requireCurrentUser()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Response> route(@PathVariable Long id) {
        return answer(bookings.route(users.requireCurrentUser(), id));
    }

    private static ResponseEntity<Response> answer(Response response) {
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    /** Up to three variants for the route (public, read-only: nothing is held). */
    @PostMapping("/plan")
    public ResponseEntity<Response> plan(@RequestBody(required = false) RouteRequest request) {
        if (!enabled) {
            return reply(404, "Routes are switched off", null);
        }
        if (request == null) {
            return reply(400, "Route is required", null);
        }
        RoutePlan plan = planner.plan(request);
        if (!plan.problems().isEmpty()) {
            return reply(400, "Check the route: " + String.join(", ", plan.problems()), plan);
        }
        return reply(200, plan.variants().isEmpty() ? "No route found" : "successful", plan);
    }

    public record ParseRequest(String text) {
    }

    /** A described trip → a draft for the form (the guest checks it; nothing is planned or booked here). */
    @PostMapping("/parse")
    public ResponseEntity<Response> parse(@RequestBody(required = false) ParseRequest body) {
        if (!enabled) {
            return reply(404, "Routes are switched off", null);
        }
        if (body == null || body.text() == null || body.text().isBlank()) {
            return reply(400, "Describe the trip, e.g. \"Yerevan 2 nights, then Dilijan 2, from 10 May, 3 people\"", null);
        }
        if (body.text().length() > 1000) {
            return reply(400, "The description is too long (1000 characters at most)", null);
        }
        return extractor.extract(body.text())
                .map(draft -> {
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("request", draft.request());
                    data.put("questions", draft.questions());
                    data.put("language", draft.language());
                    return reply(200, "successful", data);
                })
                // No AI provider or it failed: say so plainly, the form still works.
                .orElseGet(() -> reply(503, "Could not read the route right now — please fill in the form", null));
    }

    static ResponseEntity<Response> reply(int status, String message, Object data) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        response.setData(data);
        return ResponseEntity.status(status).body(response);
    }
}
