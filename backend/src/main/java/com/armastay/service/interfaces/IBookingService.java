package com.armastay.service.interfaces;

import com.armastay.dto.PaymentIntentRequest;
import com.armastay.dto.Response;
import com.armastay.entity.Booking;

public interface IBookingService {

    Response saveBooking(Long roomId, Long userId, Booking bookingRequest);

    /**
     * Route saga compensation (RTE-4): cancels one unpaid hold that belongs to a route. Paid or already cancelled
     * bookings are left as they are. True when the hold is no longer occupying the dates.
     */
    boolean releaseRouteHold(Long bookingId);

    /**
     * Route payment (RTE-5): confirms one held leg under its room lock if its nights are still free. Joins the caller's
     * transaction, so a route confirms all legs or rolls them all back. True when the leg is CONFIRMED.
     */
    boolean confirmRouteLeg(Long bookingId);

    /**
     * Route payment start (RTE-5): renews one unpaid leg hold (a new 15-minute window) under its room lock, only if its
     * nights are still free. False when the hold is gone or someone else holds the nights now.
     */
    boolean renewRouteHold(Long bookingId);

    /** Route cancellation (RTE-5): cancels one leg booking of a route (any status), no money moved here. */
    void cancelRouteLeg(Long bookingId);

    Response createCheckout(Long userId, PaymentIntentRequest request);

    Response confirmPaidBooking(String paymentIntentId, Long userId);

    Response findBookingByConfirmationCode(String confirmationCode);

    Response findBookingByConfirmationCode(String confirmationCode, Long viewerId, boolean admin);

    Response getAllBookings();

    Response getAllBookings(Integer page, Integer size);

    Response cancelBooking(Long bookingId, Long actorUserId, boolean admin);

    /** Host cancels a stay on their own listing; the guest always gets a full refund. */
    Response cancelByHost(Long bookingId, Long hostUserId);

    Response abandonCheckout(Long bookingId, Long userId);

    void expireStalePendingPayments();

    /**
     * EVP-5: could this booking's stay move to other dates? The same checks as a new booking — other stays (unpaid
     * holds included) and closed dates, guests and house rules — except that the booking does not block itself.
     */
    boolean stayIsFree(Booking booking, java.time.LocalDate checkIn, java.time.LocalDate checkOut);

    /** EVP-5: total for the same stay (room, guests) on other dates, priced like a new booking. */
    java.math.BigDecimal quoteStay(Booking booking, java.time.LocalDate checkIn, java.time.LocalDate checkOut);

    /** EVP-5: moves the stay under the listing's lock after checking again; false when the dates were taken meanwhile. */
    boolean moveStay(Long bookingId, java.time.LocalDate checkIn, java.time.LocalDate checkOut);

}
