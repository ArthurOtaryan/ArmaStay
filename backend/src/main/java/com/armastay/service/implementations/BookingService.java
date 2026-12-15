package com.armastay.service.implementations;

import com.armastay.dto.BookingDTO;
import com.armastay.dto.PaymentIntentRequest;
import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.payment.MoneyCents;
import com.armastay.payment.PaymentCharge;
import com.armastay.payment.PaymentProvider;
import com.armastay.payment.PaymentRefund;
import com.armastay.payment.PaymentSession;
import com.armastay.pricing.CancellationRefundPolicy;
import com.armastay.pricing.HouseStayRules;
import com.armastay.pricing.StayPricePolicy;
import com.armastay.pricing.StayPricePolicy.StayQuote;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.StayBlockRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.EmailService;
import com.armastay.service.hostchat.HostThreadBookingNote;
import com.armastay.service.interfaces.IBookingService;
import com.armastay.service.interfaces.IRoomService;
import com.armastay.utils.ListPage;
import com.armastay.utils.Utils;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class BookingService implements IBookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private IRoomService roomService;
    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private EmailService emailService;
    @Autowired
    private PaymentProvider paymentProvider;
    @Autowired
    private StayBlockRepository stayBlockRepository;
    @Autowired
    private HostThreadBookingNote hostThreadBookingNote;

    // Optional so hand-built test instances keep base prices.
    @Autowired(required = false)
    private com.armastay.pricing.NightlyPriceResolver nightlyPriceResolver;

    /** Optional (absent in plain unit tests): checks the event a guest links to the booking (EVP-2). */
    @Autowired(required = false)
    private com.armastay.events.EventBookingLink eventBookingLink;

    /** Optional (absent in plain unit tests): salted hashes for the review trust layer (TRU-1). */
    @Autowired(required = false)
    private com.armastay.trust.BookingSignalService bookingSignals;

    /** Optional (absent in plain unit tests): one transaction per expired hold. */
    @Autowired(required = false)
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private void linkEvent(Booking booking, Room room, Long eventId) {
        if (eventBookingLink != null) {
            eventBookingLink.apply(booking, room, eventId);
        } else {
            booking.setLinkedEventId(null);
            booking.setEventProtected(false);
        }
    }

    /** Booking total from per-night prices: the same numbers become the Stripe amount. */
    private void price(Booking booking) {
        booking.calculateTotalPrice(nightlyPrices(booking));
    }

    private java.util.List<java.math.BigDecimal> nightlyPrices(Booking booking) {
        if (nightlyPriceResolver == null) {
            long nights = com.armastay.ai.support.StayBudgetCalculator.nights(booking.getCheckInDate(), booking.getCheckOutDate());
            return java.util.Collections.nCopies((int) Math.max(0, nights), booking.getRoom().getRoomPrice());
        }
        return nightlyPriceResolver.nightlyPrices(booking.getRoom(), booking.getCheckInDate(), booking.getCheckOutDate());
    }


    // READ COMMITTED: the overlap check runs after the room lock and must see stays committed
    // meanwhile. MySQL's default REPEATABLE READ would read a snapshot from the first query.
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response saveBooking(Long roomId, Long userId, Booking bookingRequest) {
        Response response = new Response();

        try {
            requireStayDates(bookingRequest.getCheckInDate(), bookingRequest.getCheckOutDate());
            Room room = roomRepository.findByIdForUpdate(roomId)
                    .orElseThrow(() -> new OurException("Room Not Found"));
            if (room.getModerationStatus() != RoomModerationStatus.APPROVED) {
                throw new OurException("Room is not available for booking");
            }
            User user = userRepository.findById(userId).orElseThrow(() -> new OurException("User Not Found"));

            List<Booking> existingBookings = bookingRepository.findDateOverlaps(
                    roomId, bookingRequest.getCheckInDate(), bookingRequest.getCheckOutDate());

            if (!roomIsAvailable(bookingRequest, existingBookings)
                    || stayBlockRepository.existsOverlapping(
                            roomId, bookingRequest.getCheckInDate(), bookingRequest.getCheckOutDate())) {
                response.setStatusCode(409);
                response.setMessage("Room not Available for selected date range");
                return response;
            }

            requireGuestsAndHouseRules(room, bookingRequest);
            linkEvent(bookingRequest, room, bookingRequest.getLinkedEventId());

            bookingRequest.setId(null);
            bookingRequest.setRoom(room);
            bookingRequest.setUser(user);
            bookingRequest.setStatus(BookingStatus.PENDING_PAYMENT);
            bookingRequest.setPaymentIntentId(null);
            bookingRequest.setConfirmedAt(null);
            bookingRequest.setCreatedAt(Instant.now());
            bookingRequest.setTotalPrice(null);
            bookingRequest.setDiscount(null);

            price(bookingRequest);

            Booking savedBooking = saveNewBookingWithUniqueCode(bookingRequest);

            response.setStatusCode(200);
            response.setMessage("Booking successful");
            response.setBookingConfirmationCode(savedBooking.getBookingConfirmationCode());
            if (savedBooking.getPaymentIntentId() != null) {
                response.setData(Map.of("paymentIntentId", savedBooking.getPaymentIntentId()));
            }

        } catch (OurException e) {
            response.setStatusCode(e.getStatusCode());
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error saving booking for room {} and user {}", roomId, userId, e);
            response.setStatusCode(500);
            response.setMessage("Error saving booking");
        }
        return response;
    }

    // READ COMMITTED: the overlap check runs after the room lock and must see stays committed
    // meanwhile. MySQL's default REPEATABLE READ would read a snapshot from the first query.
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response createCheckout(Long userId, PaymentIntentRequest request) {
        Response response = new Response();
        try {
            if (request == null || request.getRoomId() == null
                    || request.getCheckInDate() == null || request.getCheckOutDate() == null) {
                throw new OurException("roomId, checkInDate and checkOutDate are required");
            }
            requireStayDates(request.getCheckInDate(), request.getCheckOutDate());
            Room room = roomRepository.findByIdForUpdate(request.getRoomId())
                    .orElseThrow(() -> new OurException("Room Not Found"));

            if (room.getModerationStatus() != RoomModerationStatus.APPROVED) {
                throw new OurException("Room is not available for booking");
            }
            List<Booking> mine = unpaidOverlappingHolds(
                    request.getRoomId(),
                    userId,
                    request.getCheckInDate(),
                    request.getCheckOutDate()
            );
            // Reuse a hold only for the exact same nights. A hold for other dates is released,
            // otherwise the guest would pay for (and get) the old dates.
            Booking found = mine.stream()
                    .filter(hold -> request.getCheckInDate().equals(hold.getCheckInDate())
                            && request.getCheckOutDate().equals(hold.getCheckOutDate()))
                    .findFirst()
                    .orElse(null);
            cancelExtraUnpaidHolds(mine.stream().filter(hold -> hold != found).toList());
            if (found != null) {
                bookingRepository.lockOnly(found); // the listing is locked above
            }
            // Paid or released meanwhile: an ordinary new request, with the overlap check.
            Booking sameDates = found != null && found.getStatus() == BookingStatus.PENDING_PAYMENT ? found : null;
            Booking pending;
            if (sameDates != null) {
                pending = sameDates;
                // Checked on a copy, then the old payment is closed (the new one replaces it). If either step fails, the
                // hold keeps its payment and the guests its price was counted for.
                Booking changed = new Booking();
                changed.setCheckInDate(pending.getCheckInDate());
                changed.setCheckOutDate(pending.getCheckOutDate());
                changed.setNumOfAdults(Math.max(1, request.getNumOfAdults()));
                changed.setNumOfChildren(Math.max(0, request.getNumOfChildren()));
                requireGuestsAndHouseRules(room, changed);
                releaseStripeHold(pending);
                pending.setNumOfAdults(changed.getNumOfAdults());
                pending.setNumOfChildren(changed.getNumOfChildren());
                linkEvent(pending, room, request.getLinkedEventId());
                pending.setPaymentIntentId(null);
                pending.setCreatedAt(Instant.now());
                price(pending);
                bookingRepository.save(pending);
            } else {
                pending = new Booking();
                pending.setCheckInDate(request.getCheckInDate());
                pending.setCheckOutDate(request.getCheckOutDate());
                pending.setNumOfAdults(Math.max(1, request.getNumOfAdults()));
                pending.setNumOfChildren(Math.max(0, request.getNumOfChildren()));
                pending.setLinkedEventId(request.getLinkedEventId());
                pending.setStatus(BookingStatus.PENDING_PAYMENT);

                Response saved = saveBooking(request.getRoomId(), userId, pending);
                if (saved.getStatusCode() != 200) {
                    return saved;
                }
                pending = bookingRepository.findDetailedByConfirmationCode(saved.getBookingConfirmationCode())
                        .orElseThrow(() -> new OurException("Booking Not Found"));
            }
            return attachStripeCheckout(pending, request.getRoomId());
        } catch (OurException e) {
            response.setStatusCode(400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error creating checkout for user {}", userId, e);
            response.setStatusCode(500);
            response.setMessage("Failed to create payment intent");
        }
        return response;
    }

    private Response attachStripeCheckout(Booking booking, Long roomId) {
        Response response = new Response();
        long amountCents = MoneyCents.fromMajor(booking.getTotalPrice());
        if (amountCents < 1) {
            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            throw new OurException("Invalid stay total");
        }
        try {
            PaymentSession session = paymentProvider.createPayment(amountCents, Map.of(
                    "bookingId", String.valueOf(booking.getId()),
                    "roomId", String.valueOf(roomId),
                    "amountCents", String.valueOf(amountCents)
            ));
            booking.setPaymentIntentId(session.paymentIntentId());
            bookingRepository.save(booking);

            StayQuote quote = StayPricePolicy.quote(nightlyPrices(booking), booking.getTotalNumOfGuest());
            Map<String, Object> data = new java.util.LinkedHashMap<>();
            data.put("clientSecret", session.clientSecret());
            data.put("paymentIntentId", session.paymentIntentId());
            data.put("amountCents", amountCents);
            data.put("totalPrice", booking.getTotalPrice());
            data.put("subtotal", quote != null ? quote.subtotal() : booking.getTotalPrice());
            data.put("discount", quote != null ? quote.discount() : booking.getDiscount());
            data.put("nights", quote != null ? quote.nights() : 0L);
            data.put("bookingId", booking.getId());
            response.setStatusCode(200);
            response.setMessage("Payment intent created successfully");
            response.setBookingConfirmationCode(booking.getBookingConfirmationCode());
            response.setData(data);
            return response;
        } catch (Exception e) {
            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            throw e;
        }
    }

    // READ COMMITTED: the overlap check runs after the room lock and must see stays committed
    // meanwhile. MySQL's default REPEATABLE READ would read a snapshot from the first query.
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response confirmPaidBooking(String paymentIntentId, Long userId) {
        Response response = new Response();
        try {
            if (paymentIntentId == null || paymentIntentId.isBlank()) {
                throw new OurException("paymentIntentId is required");
            }
            Booking booking = bookingRepository.findDetailedByPaymentIntentId(paymentIntentId)
                    .orElseThrow(() -> new OurException("Booking Not Found"));
            if (userId != null && (booking.getUser() == null || !booking.getUser().getId().equals(userId))) {
                throw new OurException("Booking Not Found");
            }

            Response finished = answerIfFinished(booking);
            if (finished != null) {
                return finished;
            }

            PaymentCharge charge = paymentProvider.getCharge(paymentIntentId);
            if (charge == null) {
                response.setStatusCode(502); // 5xx: Stripe sends the webhook again
                response.setMessage("Could not read the payment, try again");
                return response;
            }
            if (!charge.succeeded()) {
                throw new OurException("Payment has not succeeded");
            }
            // Stripe is asked before the locks, so the booking may have changed meanwhile.
            bookingRepository.lockWithRoom(booking);
            if (!paymentIntentId.equals(booking.getPaymentIntentId())) {
                // The guest opened the checkout again: that cancelled or refunded this payment.
                response.setStatusCode(409);
                response.setMessage("This payment was replaced by a newer one");
                return response;
            }
            finished = answerIfFinished(booking);
            if (finished != null) {
                return finished;
            }
            long expectedCents = MoneyCents.fromMajor(booking.getTotalPrice());
            if (charge.amountCents() != expectedCents) {
                return refundPaidAndCancel(
                        booking,
                        400,
                        "Payment amount does not match booking total"
                );
            }

            if (booking.getRoom() == null || booking.getRoom().getId() == null) {
                throw new OurException("Room Not Found");
            }
            Long bookingId = booking.getId();
            List<Booking> others = bookingRepository.findDateOverlaps(
                    booking.getRoom().getId(), booking.getCheckInDate(), booking.getCheckOutDate()).stream()
                    .filter(existing -> bookingId == null || !bookingId.equals(existing.getId()))
                    .toList();
            if (!roomIsAvailable(booking, others)
                    || stayBlockRepository.existsOverlapping(
                            booking.getRoom().getId(), booking.getCheckInDate(), booking.getCheckOutDate())) {
                return refundPaidAndCancel(
                        booking,
                        409,
                        "Room not Available for selected date range"
                );
            }

            booking.setStatus(BookingStatus.CONFIRMED);
            bookingRepository.save(booking);
            if (bookingSignals != null) {
                afterCommit(() -> bookingSignals.onPaid(bookingId, charge.cardFingerprint()));
            }
            hostThreadBookingNote.record(booking);
            touchEmailGraph(booking);
            // SMTP can take seconds; send after commit so the room row lock is already released.
            afterCommit(() -> {
                try {
                    emailService.sendBookingConfirmationEmail(booking);
                } catch (Exception e) {
                    log.error("Failed to send confirmation email: {}", e.getMessage());
                }
                notifyLandlordOfBooking(booking);
            });

            response.setStatusCode(200);
            response.setMessage("Booking successful");
            response.setBookingConfirmationCode(booking.getBookingConfirmationCode());
        } catch (OurException e) {
            response.setStatusCode(400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error confirming paid booking", e);
            response.setStatusCode(500);
            response.setMessage("Error confirming booking");
        }
        return response;
    }

    /** The answer for a booking that no longer waits for its payment; null when it still does. */
    private Response answerIfFinished(Booking booking) {
        if (booking.getStatus() != BookingStatus.CONFIRMED && booking.getStatus() != BookingStatus.CANCELLED) {
            return null;
        }
        Response response = new Response();
        // Cancelled after payment: its refund was already decided. Only a payment for a hold that was never confirmed
        // goes back in full.
        if (booking.getStatus() == BookingStatus.CANCELLED && booking.getConfirmedAt() == null) {
            try {
                refundLatePayment(booking);
            } catch (IllegalStateException refundError) {
                log.error("Stripe refund failed for cancelled booking {}: {}", booking.getId(), refundError.getMessage(), refundError);
                response.setStatusCode(502);
                response.setMessage("Could not refund Stripe payment. Booking was not cancelled.");
                return response;
            }
        }
        response.setStatusCode(200);
        response.setMessage(booking.getStatus() == BookingStatus.CONFIRMED ? "Booking successful" : "Booking is cancelled");
        response.setBookingConfirmationCode(booking.getBookingConfirmationCode());
        return response;
    }

    @Override
    public Response findBookingByConfirmationCode(String confirmationCode) {
        return findBookingByConfirmationCode(confirmationCode, null, false);
    }

    @Override
    public Response findBookingByConfirmationCode(String confirmationCode, Long viewerId, boolean admin) {

        Response response = new Response();

        try {
            Booking booking = bookingRepository.findDetailedByConfirmationCode(confirmationCode)
                    .orElseThrow(() -> new OurException("Booking Not Found"));
            boolean owner = admin || (viewerId != null
                    && booking.getUser() != null
                    && viewerId.equals(booking.getUser().getId()));
            BookingDTO bookingDTO = owner
                    ? Utils.mapBookingEntityToBookingDTOPlusBookedRooms(booking, true, true)
                    : Utils.mapBookingEntityToPublicConfirmationDTO(booking);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setBooking(bookingDTO);

        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());

        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error Finding a booking");

        }
        return response;
    }

    @Override
    public Response getAllBookings() {
        return getAllBookings(null, null);
    }

    @Override
    public Response getAllBookings(Integer page, Integer size) {

        Response response = new Response();

        try {
            Page<Booking> bookingPage = bookingRepository.findAllDetailed(ListPage.of(page, size));
            List<BookingDTO> bookingDTOList = Utils.mapBookingListEntityToBookingListDTO(bookingPage.getContent());
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setBookingList(bookingDTOList);
            response.setTotalCount(bookingPage.getTotalElements());

        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());

        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error Getting all bookings");

        }
        return response;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response abandonCheckout(Long bookingId, Long userId) {
        Response response = new Response();
        try {
            if (bookingId == null || userId == null) {
                throw new OurException("Booking Not Found");
            }
            Booking booking = bookingRepository.findByIdWithDetails(bookingId)
                    .orElseThrow(() -> new OurException("Booking Not Found"));
            if (booking.getUser() == null || !booking.getUser().getId().equals(userId)) {
                throw new OurException("Booking Not Found");
            }
            if (booking.getItineraryId() != null) {
                response.setStatusCode(409);
                response.setMessage("This stay is part of a route and is released only with it");
                return response;
            }
            bookingRepository.lockWithRoom(booking);
            if (booking.getStatus() == BookingStatus.CONFIRMED) {
                response.setStatusCode(409);
                response.setMessage("Paid booking cannot be abandoned");
                return response;
            }
            if (booking.getConfirmedAt() == null) { // otherwise it was cancelled after payment and its refund is decided
                releaseStripeHold(booking);
            }
            if (booking.getStatus() != BookingStatus.CANCELLED) {
                booking.setStatus(BookingStatus.CANCELLED);
                bookingRepository.save(booking);
            }
            cancelOverlappingUnpaidHolds(booking, userId);
            response.setStatusCode(200);
            response.setMessage("Checkout released");
        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error abandoning checkout {}", bookingId, e);
            response.setStatusCode(500);
            response.setMessage("Error releasing checkout");
        }
        return response;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response cancelBooking(Long bookingId, Long actorUserId, boolean admin) {
        Response response = new Response();
        try {
            Optional<Booking> optionalBooking = bookingRepository.findByIdWithDetails(bookingId);
            if (optionalBooking.isEmpty()) {
                response.setStatusCode(404);
                response.setMessage("Booking not found");
                return response;
            }
            Booking booking = optionalBooking.get();
            if (!admin && (booking.getUser() == null || !booking.getUser().getId().equals(actorUserId))) {
                response.setStatusCode(403);
                response.setMessage("You can only cancel your own booking");
                return response;
            }
            if (booking.getItineraryId() != null) {
                // The money is on the route's one payment: this leg is cancelled with its route, which refunds it.
                response.setStatusCode(409);
                response.setMessage("This stay is part of a route; cancel it from the route so the refund is right");
                return response;
            }
            bookingRepository.lockWithRoom(booking);
            if (booking.getStatus() == BookingStatus.CANCELLED) {
                response.setStatusCode(200);
                response.setMessage("Booking cancelled successfully");
                return response;
            }

            // Guests follow the listing's cancellation policy; an admin cancel always refunds in full.
            int refundPercent = 100;
            if (!admin && booking.getStatus() == BookingStatus.CONFIRMED) {
                CancellationRefundPolicy.Decision decision = CancellationRefundPolicy.forGuest(
                        booking.getRoom() == null ? null : booking.getRoom().getCancellationPolicy(),
                        booking.getCheckInDate(),
                        LocalDate.now(ZoneId.of("Asia/Yerevan"))
                );
                if (!decision.allowed()) {
                    response.setStatusCode(409);
                    response.setMessage(decision.reason());
                    return response;
                }
                refundPercent = decision.refundPercent();
            }

            PaymentRefund refund = refundForCancellation(booking, refundPercent);
            closeOpenPayment(booking, refund);
            if (refund != null) {
                response.setData(Map.of(
                        "refundId", refund.id(),
                        "refundAmount", refund.amount() == null ? 0L : refund.amount(),
                        "refundStatus", refund.status() == null ? "" : refund.status(),
                        "refundPercent", refundPercent
                ));
            }

            touchEmailGraph(booking);
            afterCommit(() -> {
                try {
                    emailService.sendBookingCancellationEmail(booking);
                    log.info("Cancellation email sent successfully for booking {}", bookingId);
                } catch (Exception e) {
                    log.error("Failed to send cancellation email for booking {}: {}", bookingId, e.getMessage());
                }
                notifyLandlordOfCancellation(booking);
            });

            boolean paid = booking.getStatus() == BookingStatus.CONFIRMED;
            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            hostThreadBookingNote.record(booking);
            response.setStatusCode(200);
            if (refund != null) {
                response.setMessage(refundPercent >= 100
                        ? "Booking cancelled. Stripe refund issued to the same card."
                        : "Booking cancelled. " + refundPercent + "% refunded to the same card under the cancellation policy.");
            } else if (paid && refundPercent == 0) {
                response.setMessage("Booking cancelled. No refund under the cancellation policy.");
            } else {
                response.setMessage("Booking cancelled successfully");
            }
        } catch (IllegalStateException e) {
            log.error("Stripe refund failed for booking {}: {}", bookingId, e.getMessage(), e);
            response.setStatusCode(502);
            response.setMessage("Could not refund Stripe payment. Booking was not cancelled.");
        } catch (Exception e) {
            log.error("Error cancelling booking {}: {}", bookingId, e.getMessage(), e);
            response.setStatusCode(500);
            response.setMessage("Error cancelling booking");
        }
        return response;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response cancelByHost(Long bookingId, Long hostUserId) {
        Response response = new Response();
        try {
            Booking booking = bookingRepository.findByIdWithDetails(bookingId).orElse(null);
            boolean ownListing = booking != null
                    && booking.getRoom() != null
                    && booking.getRoom().getOwner() != null
                    && booking.getRoom().getOwner().getId() != null
                    && booking.getRoom().getOwner().getId().equals(hostUserId);
            if (!ownListing) {
                // Same answer for "missing" and "not yours": do not reveal other hosts' bookings.
                response.setStatusCode(404);
                response.setMessage("Booking not found");
                return response;
            }
            if (booking.getItineraryId() != null) {
                // The money is on the route's one payment: this leg is cancelled with its route, which refunds it.
                response.setStatusCode(409);
                response.setMessage("This stay is part of a route; cancel it from the route so the refund is right");
                return response;
            }
            bookingRepository.lockWithRoom(booking);
            if (booking.getStatus() == BookingStatus.CANCELLED) {
                response.setStatusCode(200);
                response.setMessage("Booking cancelled successfully");
                return response;
            }
            LocalDate today = LocalDate.now(ZoneId.of("Asia/Yerevan"));
            if (booking.getCheckOutDate() != null && !booking.getCheckOutDate().isAfter(today)) {
                response.setStatusCode(409);
                response.setMessage("This stay has already ended and cannot be cancelled");
                return response;
            }

            PaymentRefund refund = refundSucceededCharge(booking);
            closeOpenPayment(booking, refund);
            if (refund != null) {
                response.setData(Map.of(
                        "refundId", refund.id(),
                        "refundAmount", refund.amount() == null ? 0L : refund.amount(),
                        "refundStatus", refund.status() == null ? "" : refund.status()
                ));
            }
            touchEmailGraph(booking);
            afterCommit(() -> {
                try {
                    emailService.sendBookingCancellationEmail(booking);
                } catch (Exception e) {
                    log.error("Failed to send host-cancellation email for booking {}: {}", bookingId, e.getMessage());
                }
            });

            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            hostThreadBookingNote.record(booking);
            response.setStatusCode(200);
            response.setMessage(refund != null
                    ? "Booking cancelled. The guest was refunded in full."
                    : "Booking cancelled successfully");
        } catch (IllegalStateException e) {
            log.error("Stripe refund failed for host cancellation {}: {}", bookingId, e.getMessage(), e);
            response.setStatusCode(502);
            response.setMessage("Could not refund Stripe payment. Booking was not cancelled.");
        } catch (Exception e) {
            log.error("Error cancelling booking {} by host: {}", bookingId, e.getMessage(), e);
            response.setStatusCode(500);
            response.setMessage("Error cancelling booking");
        }
        return response;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean confirmRouteLeg(Long bookingId) {
        Booking booking = bookingId == null ? null : bookingRepository.findByIdWithDetails(bookingId).orElse(null);
        if (booking == null || booking.getItineraryId() == null) {
            return false;
        }
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            return true;
        }
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            return false;
        }
        bookingRepository.lockWithRoom(booking);
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            return booking.getStatus() == BookingStatus.CONFIRMED;
        }
        Long roomId = booking.getRoom().getId();
        boolean taken = bookingRepository.findDateOverlaps(roomId, booking.getCheckInDate(), booking.getCheckOutDate()).stream()
                .filter(other -> !other.getId().equals(booking.getId()))
                .anyMatch(Booking::occupiesDates)
                || stayBlockRepository.existsOverlapping(roomId, booking.getCheckInDate(), booking.getCheckOutDate());
        if (taken) {
            return false;
        }
        booking.setStatus(BookingStatus.CONFIRMED);
        bookingRepository.save(booking);
        return true;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean renewRouteHold(Long bookingId) {
        Booking booking = bookingId == null ? null : bookingRepository.findByIdWithDetails(bookingId).orElse(null);
        if (booking == null || booking.getItineraryId() == null || booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            return false;
        }
        bookingRepository.lockWithRoom(booking);
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            return false;
        }
        Long roomId = booking.getRoom().getId();
        boolean taken = bookingRepository.findDateOverlaps(roomId, booking.getCheckInDate(), booking.getCheckOutDate()).stream()
                .filter(other -> !other.getId().equals(booking.getId()))
                .anyMatch(Booking::occupiesDates)
                || stayBlockRepository.existsOverlapping(roomId, booking.getCheckInDate(), booking.getCheckOutDate());
        if (taken) {
            return false;
        }
        booking.setCreatedAt(Instant.now());
        bookingRepository.save(booking);
        return true;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cancelRouteLeg(Long bookingId) {
        Booking booking = bookingId == null ? null : bookingRepository.findByIdWithDetails(bookingId).orElse(null);
        if (booking == null || booking.getItineraryId() == null) {
            return;
        }
        bookingRepository.lockOnly(booking);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return;
        }
        booking.setStatus(BookingStatus.CANCELLED);
        bookingRepository.save(booking);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean releaseRouteHold(Long bookingId) {
        if (bookingId == null) {
            return true;
        }
        Booking booking = bookingRepository.findByIdWithDetails(bookingId).orElse(null);
        if (booking == null) {
            return true;
        }
        bookingRepository.lockOnly(booking);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return true;
        }
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT || booking.getItineraryId() == null) {
            return false; // confirmed (paid) or not a route hold: never touched by compensation
        }
        releaseStripeHold(booking);
        booking.setStatus(BookingStatus.CANCELLED);
        bookingRepository.save(booking);
        return true;
    }

    /** Each hold in its own transaction: one failure neither undoes nor blocks the others. */
    @Override
    public void expireStalePendingPayments() {
        Instant cutoff = Instant.now().minus(BookingStatus.PENDING_HOLD);
        List<Booking> stale = bookingRepository.findByStatusAndCreatedAtBefore(
                BookingStatus.PENDING_PAYMENT,
                cutoff
        );
        if (stale == null || stale.isEmpty()) {
            return;
        }
        for (Booking listed : stale) {
            if (listed.getItineraryId() != null) {
                continue; // a route leg: the route's own expiry releases all legs together
            }
            try {
                if (transactionManager == null) {
                    expireOnePendingPayment(listed.getId(), cutoff);
                } else {
                    org.springframework.transaction.support.TransactionTemplate one =
                            new org.springframework.transaction.support.TransactionTemplate(transactionManager);
                    // READ COMMITTED: checks after the locks must see what others committed meanwhile.
                    one.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
                    one.executeWithoutResult(status -> expireOnePendingPayment(listed.getId(), cutoff));
                }
            } catch (RuntimeException e) {
                log.error("Could not expire booking {}, trying again next time", listed.getId(), e);
            }
        }
    }

    private void expireOnePendingPayment(Long bookingId, Instant cutoff) {
        if (bookingId == null) {
            return;
        }
        Booking booking = bookingRepository.findByIdWithDetails(bookingId).orElse(null);
        if (booking == null) {
            return;
        }
        bookingRepository.lockWithRoom(booking);
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT
                || (booking.getCreatedAt() != null && !booking.getCreatedAt().isBefore(cutoff))) {
            return; // paid, cancelled, or the guest opened the checkout again: the hold has a new payment and time
        }
        String paymentIntentId = booking.getPaymentIntentId();
        if (paymentIntentId != null && !paymentIntentId.isBlank()) {
            PaymentCharge charge = paymentProvider.getCharge(paymentIntentId);
            if (charge == null) {
                log.error("Skipping expiry for booking {} until Stripe payment can be read", bookingId);
                return;
            }
            if (charge.succeeded()) {
                // The guest paid but the browser never confirmed (tab closed, no webhook).
                // Confirm if the nights are still free; confirmPaidBooking refunds on conflict.
                confirmPaidBooking(paymentIntentId, null);
                return;
            }
        }
        try {
            releaseStripeHold(booking);
        } catch (RuntimeException e) {
            log.error("Skipping expiry for booking {} until Stripe hold can be released: {}", bookingId, e.getMessage(), e);
            return;
        }
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            return;
        }
        booking.setStatus(BookingStatus.CANCELLED);
        bookingRepository.save(booking);
    }

    private Booking saveNewBookingWithUniqueCode(Booking bookingRequest) {
        DataIntegrityViolationException lastConflict = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            String code = Utils.generateRandomConfirmationCode(10);
            if (bookingRepository.existsByBookingConfirmationCode(code)) {
                continue;
            }
            bookingRequest.setBookingConfirmationCode(code);
            try {
                Booking saved = bookingRepository.save(bookingRequest);
                if (bookingSignals != null) {
                    afterCommit(() -> bookingSignals.onBookingCreated(saved.getId()));
                }
                return saved;
            } catch (DataIntegrityViolationException e) {
                lastConflict = e;
                log.warn("Confirmation code collision on attempt {}, retrying", attempt + 1);
            }
        }
        throw lastConflict != null
                ? lastConflict
                : new IllegalStateException("Could not allocate a unique confirmation code");
    }

    private Response refundPaidAndCancel(Booking booking, int statusCode, String message) {
        Response response = new Response();
        try {
            PaymentRefund refund = refundSucceededCharge(booking);
            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            hostThreadBookingNote.record(booking);
            response.setStatusCode(statusCode);
            response.setMessage(message);
            if (refund != null) {
                response.setData(Map.of(
                        "refundId", refund.id(),
                        "refundAmount", refund.amount() == null ? 0L : refund.amount(),
                        "refundStatus", refund.status() == null ? "" : refund.status()
                ));
            }
            return response;
        } catch (IllegalStateException e) {
            log.error("Stripe refund failed after paid confirm conflict for booking {}: {}",
                    booking.getId(), e.getMessage(), e);
            response.setStatusCode(502);
            response.setMessage("Could not refund Stripe payment. Booking was not cancelled.");
            return response;
        }
    }

    private void requireGuestsAndHouseRules(Room room, Booking booking) {
        if (booking.getNumOfAdults() > room.getMaxAdults()) {
            throw new OurException("Number of adults exceeds room capacity. Maximum allowed " + room.getMaxAdults(), 400);
        }
        if (booking.getNumOfChildren() > room.getMaxChildren()) {
            throw new OurException("Number of children exceeds room capacity. Maximum allowed " + room.getMaxChildren(), 400);
        }
        String houseRule = HouseStayRules.violationMessage(room, booking.getCheckInDate(), booking.getCheckOutDate());
        if (houseRule != null) {
            throw new OurException(houseRule, 400);
        }
    }

    private PaymentRefund refundForCancellation(Booking booking, int refundPercent) {
        if (refundPercent >= 100) {
            return refundSucceededCharge(booking);
        }
        String paymentIntentId = booking.getPaymentIntentId();
        if (refundPercent <= 0 || paymentIntentId == null || paymentIntentId.isBlank()) {
            return null;
        }
        PaymentCharge charge = paymentProvider.getCharge(paymentIntentId);
        if (charge == null) {
            throw new IllegalStateException("Could not read Stripe payment " + paymentIntentId);
        }
        if (!charge.succeeded()) {
            return null;
        }
        // A move with an event may already have refunded a part: the total is what the stay costs now.
        long paidCents = booking.getTotalPrice() == null ? charge.amountCents()
                : Math.min(charge.amountCents(), MoneyCents.fromMajor(booking.getTotalPrice()));
        long cents = CancellationRefundPolicy.refundCents(paidCents, refundPercent);
        return cents > 0 ? paymentProvider.refund(paymentIntentId, cents, "booking-" + booking.getId() + "-cancel") : null;
    }

    /** Runs after the surrounding transaction commits, or right away when there is none (tests, jobs). */
    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private void releaseStripeHold(Booking booking) {
        String paymentIntentId = booking.getPaymentIntentId();
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            return;
        }
        PaymentCharge charge = paymentProvider.getCharge(paymentIntentId);
        if (charge == null) {
            throw new IllegalStateException("Could not read Stripe payment " + paymentIntentId);
        }
        if (charge.succeeded()) {
            refundSucceededCharge(booking);
            return;
        }
        paymentProvider.cancelOpenPayment(paymentIntentId);
    }

    /** An unpaid hold is being cancelled: its checkout page must not take money any more. */
    private void closeOpenPayment(Booking booking, PaymentRefund refund) {
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT && refund == null) {
            paymentProvider.cancelOpenPayment(booking.getPaymentIntentId());
        }
    }

    /** A payment for a hold that was cancelled before it was confirmed. Throws when Stripe cannot be read. */
    private void refundLatePayment(Booking booking) {
        String paymentIntentId = booking.getPaymentIntentId();
        if (paymentIntentId != null && !paymentIntentId.isBlank() && paymentProvider.getCharge(paymentIntentId) == null) {
            throw new IllegalStateException("Could not read Stripe payment " + paymentIntentId);
        }
        refundSucceededCharge(booking);
    }

    private PaymentRefund refundSucceededCharge(Booking booking) {
        String paymentIntentId = booking.getPaymentIntentId();
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            return null;
        }
        PaymentCharge charge = paymentProvider.getCharge(paymentIntentId);
        if (charge == null) {
            if (booking.getStatus() == BookingStatus.CONFIRMED) {
                throw new IllegalStateException("Could not read Stripe payment " + paymentIntentId);
            }
            log.info("No Stripe charge for unpaid booking {}, skipping refund", booking.getId());
            return null;
        }
        if (!charge.succeeded()) {
            log.info("Payment was not successful, skipping refund. Payment status: {}", charge.status());
            return null;
        }
        try {
            PaymentRefund refund = paymentProvider.refund(paymentIntentId);
            log.info("Refund processed for booking {}: {}", booking.getId(), refund.id());
            return refund;
        } catch (RuntimeException e) {
            if (alreadyRefunded(e)) {
                log.info("Stripe charge already refunded for booking {}", booking.getId());
                return new PaymentRefund("already-refunded", charge.amountCents(), "succeeded");
            }
            throw e;
        }
    }

    private static boolean alreadyRefunded(Throwable error) {
        StringBuilder text = new StringBuilder(String.valueOf(error.getMessage()));
        Throwable cause = error.getCause();
        if (cause != null && cause.getMessage() != null) {
            text.append(' ').append(cause.getMessage());
        }
        String lower = text.toString().toLowerCase();
        return lower.contains("already been refunded")
                || lower.contains("already refunded")
                || lower.contains("charge_already_refunded");
    }


    @Override
    @Transactional(readOnly = true)
    public boolean stayIsFree(Booking booking, LocalDate checkIn, LocalDate checkOut) {
        if (booking == null || booking.getRoom() == null || checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)
                || checkIn.isBefore(LocalDate.now(ZoneId.of("Asia/Yerevan")))) {
            return false;
        }
        Long roomId = booking.getRoom().getId();
        Booking probe = new Booking();
        probe.setCheckInDate(checkIn);
        probe.setCheckOutDate(checkOut);
        probe.setNumOfAdults(booking.getNumOfAdults());
        probe.setNumOfChildren(booking.getNumOfChildren());
        List<Booking> others = bookingRepository.findDateOverlaps(roomId, checkIn, checkOut).stream()
                .filter(other -> !other.getId().equals(booking.getId()))
                .toList();
        if (!roomIsAvailable(probe, others) || stayBlockRepository.existsOverlapping(roomId, checkIn, checkOut)) {
            return false;
        }
        Room room = roomRepository.findById(roomId).orElse(null);
        if (room == null) {
            return false;
        }
        try {
            requireGuestsAndHouseRules(room, probe);
            return true;
        } catch (OurException rule) {
            return false;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public java.math.BigDecimal quoteStay(Booking booking, LocalDate checkIn, LocalDate checkOut) {
        Booking probe = new Booking();
        probe.setRoom(roomRepository.findById(booking.getRoom().getId()).orElseThrow(() -> new OurException("Room Not Found")));
        probe.setCheckInDate(checkIn);
        probe.setCheckOutDate(checkOut);
        probe.setNumOfAdults(booking.getNumOfAdults());
        probe.setNumOfChildren(booking.getNumOfChildren());
        probe.setTotalNumOfGuest(booking.getTotalNumOfGuest());
        price(probe);
        return probe.getTotalPrice();
    }

    // READ COMMITTED as for new bookings: the check after the lock must see stays committed meanwhile.
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean moveStay(Long bookingId, LocalDate checkIn, LocalDate checkOut) {
        Booking booking = bookingRepository.findById(bookingId).orElseThrow(() -> new OurException("Booking Not Found"));
        bookingRepository.lockWithRoom(booking);
        if (booking.getStatus() != BookingStatus.CONFIRMED || !stayIsFree(booking, checkIn, checkOut)) {
            return false;
        }
        booking.setCheckInDate(checkIn);
        booking.setCheckOutDate(checkOut);
        bookingRepository.save(booking);
        return true;
    }

    public boolean roomIsAvailable(Booking bookingRequest, List<Booking> existingBookings) {
        if (existingBookings == null || existingBookings.isEmpty()) {
            return true;
        }

        LocalDate requestIn = bookingRequest.getCheckInDate();
        LocalDate requestOut = bookingRequest.getCheckOutDate();
        if (requestIn == null || requestOut == null) {
            return false;
        }

        return existingBookings.stream()
                .filter(Booking::occupiesDates)
                .noneMatch(existing -> rangesOverlap(
                        requestIn,
                        requestOut,
                        existing.getCheckInDate(),
                        existing.getCheckOutDate()
                ));
    }

    private List<Booking> unpaidOverlappingHolds(Long roomId, Long userId, LocalDate checkIn, LocalDate checkOut) {
        if (roomId == null || userId == null) {
            return List.of();
        }
        return bookingRepository.findPendingOverlapsForUser(roomId, userId, checkIn, checkOut).stream()
                .filter(Booking::occupiesDates)
                .filter(existing -> existing.getUser() != null && userId.equals(existing.getUser().getId()))
                .filter(existing -> existing.getItineraryId() == null) // a route hold is released only with its route
                .filter(existing -> rangesOverlap(
                        checkIn,
                        checkOut,
                        existing.getCheckInDate(),
                        existing.getCheckOutDate()
                ))
                .sorted(Comparator.comparing(Booking::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .toList();
    }

    private void cancelExtraUnpaidHolds(List<Booking> extras) {
        for (Booking extra : extras) {
            bookingRepository.lockOnly(extra);
            if (extra.getStatus() != BookingStatus.PENDING_PAYMENT) {
                continue; // paid or released meanwhile
            }
            releaseStripeHold(extra);
            extra.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(extra);
        }
    }

    private void requireStayDates(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            throw new OurException("Check-in and check-out dates are required", 400);
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new OurException("Check-out date must be after check-in date", 400);
        }
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Yerevan"));
        if (checkIn.isBefore(today)) {
            throw new OurException("Check-in date cannot be in the past", 400);
        }
    }

    private void cancelOverlappingUnpaidHolds(Booking seed, Long userId) {
        if (seed == null || seed.getRoom() == null) {
            return;
        }
        Long seedId = seed.getId();
        List<Booking> extras = unpaidOverlappingHolds(
                seed.getRoom().getId(),
                userId,
                seed.getCheckInDate(),
                seed.getCheckOutDate()
        ).stream()
                .filter(existing -> seedId == null || !seedId.equals(existing.getId()))
                .toList();
        cancelExtraUnpaidHolds(extras);
    }

    /** Stays occupy [checkIn, checkOut); checkout morning is free for the next guest. */
    private boolean rangesOverlap(LocalDate aIn, LocalDate aOut, LocalDate bIn, LocalDate bOut) {
        if (aIn == null || aOut == null || bIn == null || bOut == null) {
            return false;
        }
        return aIn.isBefore(bOut) && bIn.isBefore(aOut);
    }

    private void touchEmailGraph(Booking booking) {
        if (booking == null) {
            return;
        }
        if (booking.getUser() != null) {
            Hibernate.initialize(booking.getUser());
        }
        if (booking.getRoom() != null) {
            Hibernate.initialize(booking.getRoom());
            Hibernate.initialize(booking.getRoom().getOwner());
        }
    }

    private void notifyLandlordOfBooking(Booking booking) {
        if (!hasLandlordOwner(booking)) {
            return;
        }
        try {
            touchEmailGraph(booking);
            emailService.sendLandlordBookingNotification(booking);
        } catch (Exception e) {
            log.error("Failed to send landlord booking email: {}", e.getMessage());
        }
    }

    private void notifyLandlordOfCancellation(Booking booking) {
        if (!hasLandlordOwner(booking)) {
            return;
        }
        try {
            touchEmailGraph(booking);
            emailService.sendLandlordBookingCancellation(booking);
        } catch (Exception e) {
            log.error("Failed to send landlord cancellation email: {}", e.getMessage());
        }
    }

    private boolean hasLandlordOwner(Booking booking) {
        return booking != null
                && booking.getRoom() != null
                && booking.getRoom().getOwner() != null
                && booking.getRoom().getOwner().getEmail() != null
                && !booking.getRoom().getOwner().getEmail().isBlank();
    }
}
