package com.armastay.controller;


import com.armastay.dto.ConfirmPaymentRequest;
import com.armastay.dto.CreateBookingRequest;
import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.security.UserRoles;
import com.armastay.service.interfaces.IBookingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/bookings")

public class BookingController {

    @Autowired
    private IBookingService bookingService;
    @Autowired
    private AuthenticatedUserResolver authenticatedUserResolver;

    /**
     * @deprecated Creates an unpaid 15-minute hold without a Stripe payment. The web app books
     * through {@code POST /api/payment-intent}; kept only for older API clients.
     */
    @Deprecated
    @PostMapping("/book-room/{roomId}/{userId}")
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('USER')")
    public ResponseEntity<Response> saveBookings(@PathVariable Long roomId,
                                                 @PathVariable Long userId,
                                                 @Valid @RequestBody CreateBookingRequest bookingRequest) {
        try {
            User currentUser = authenticatedUserResolver.requireCurrentUser();
            if (!UserRoles.isSelfOrAdmin(currentUser.getId(), userId)) {
                return forbidden("You can only book for your own account");
            }
            Response response = bookingService.saveBooking(roomId, userId, bookingRequest.toEntity());
            return ResponseEntity.status(response.getStatusCode()).body(response);
        } catch (OurException e) {
            return unauthorized(e);
        }
    }

    @GetMapping("/all")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Response> getAllBookings(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        Response response = bookingService.getAllBookings(page, size);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/get-by-confirmation-code/{confirmationCode}")
    @PreAuthorize("permitAll()")
    public ResponseEntity<Response> getBookingByConfirmationCode(@PathVariable String confirmationCode) {
        Long viewerId = null;
        boolean admin = false;
        try {
            User viewer = authenticatedUserResolver.requireCurrentUser();
            if (viewer != null) {
                viewerId = viewer.getId();
                admin = UserRoles.isAdminSession();
            }
        } catch (OurException ignored) {
            viewerId = null;
            admin = false;
        }
        Response response = bookingService.findBookingByConfirmationCode(confirmationCode, viewerId, admin);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/cancel/{bookingId}")
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('USER')")
    public ResponseEntity<Response> cancelBooking(@PathVariable Long bookingId) {
        try {
            User currentUser = authenticatedUserResolver.requireCurrentUser();
            Response response = bookingService.cancelBooking(
                    bookingId,
                    currentUser.getId(),
                    UserRoles.isAdminSession()
            );
            return ResponseEntity.status(response.getStatusCode()).body(response);
        } catch (OurException e) {
            return unauthorized(e);
        }
    }

    @PostMapping("/abandon/{bookingId}")
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('USER')")
    public ResponseEntity<Response> abandonCheckout(@PathVariable Long bookingId) {
        try {
            User user = authenticatedUserResolver.requireCurrentUser();
            Response response = bookingService.abandonCheckout(bookingId, user.getId());
            return ResponseEntity.status(response.getStatusCode()).body(response);
        } catch (OurException e) {
            return unauthorized(e);
        }
    }

    @PostMapping("/confirm")
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('USER')")
    public ResponseEntity<Response> confirmBooking(@RequestBody ConfirmPaymentRequest request) {
        try {
            User user = authenticatedUserResolver.requireCurrentUser();
            Response response = bookingService.confirmPaidBooking(request.getPaymentIntentId(), user.getId());
            return ResponseEntity.status(response.getStatusCode()).body(response);
        } catch (OurException e) {
            return unauthorized(e);
        }
    }

    private static ResponseEntity<Response> forbidden(String message) {
        Response response = new Response();
        response.setStatusCode(403);
        response.setMessage(message);
        return ResponseEntity.status(403).body(response);
    }

    private static ResponseEntity<Response> unauthorized(OurException e) {
        Response response = new Response();
        response.setStatusCode(401);
        response.setMessage(e.getMessage());
        return ResponseEntity.status(401).body(response);
    }

}
