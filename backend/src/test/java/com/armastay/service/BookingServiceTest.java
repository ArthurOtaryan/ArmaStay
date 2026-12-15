package com.armastay.service;

import com.armastay.dto.PaymentIntentRequest;
import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.payment.PaymentCharge;
import com.armastay.payment.PaymentProvider;
import com.armastay.payment.PaymentSession;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.StayBlockRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.EmailService;
import com.armastay.service.hostchat.HostThreadBookingNote;
import com.armastay.service.implementations.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private PaymentProvider paymentProvider;

    @Mock
    private StayBlockRepository stayBlockRepository;

    @Mock
    private HostThreadBookingNote hostThreadBookingNote;

    @InjectMocks
    private BookingService bookingService;

    private Room testRoom;
    private User testUser;
    private Booking testBooking;

    @BeforeEach
    void setUp() {
        // Setup test room
        testRoom = new Room();
        testRoom.setId(1L);
        testRoom.setRoomType("Standard");
        testRoom.setRoomPrice(new BigDecimal("100.00"));
        testRoom.setMaxAdults(2);
        testRoom.setMaxChildren(1);
        testRoom.setBookings(new ArrayList<>());

        // Setup test user
        testUser = new User();
        testUser.setId(1L);
        testUser.setEmail("test@example.com");
        testUser.setFirstName("Test");
        testUser.setLastName("User");
        testUser.setCountryCode("+1");
        testUser.setPhoneNumber("1234567890");
        testUser.setPassword("password123");
        testUser.setRole("USER");

        // Setup test booking
        testBooking = new Booking();
        testBooking.setId(1L);
        testBooking.setCheckInDate(LocalDate.now().plusDays(1));
        testBooking.setCheckOutDate(LocalDate.now().plusDays(3));
        testBooking.setNumOfAdults(2);
        testBooking.setNumOfChildren(1);
        testBooking.setRoom(testRoom);
        testBooking.setUser(testUser);
        testBooking.setBookingConfirmationCode("ABC123");
    }

    @Test
    void testSaveBooking_Success() {
        // Arrange
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(anyLong(), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        doNothing().when(emailService).sendBookingConfirmationEmail(any(Booking.class));

        // Act
        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("Booking successful", response.getMessage());
        assertNotNull(response.getBookingConfirmationCode());
        
        verify(roomRepository).findByIdForUpdate(1L);
        verify(userRepository).findById(1L);
        verify(bookingRepository).save(any(Booking.class));
        verify(emailService, never()).sendBookingConfirmationEmail(any(Booking.class));
        verify(emailService, never()).sendLandlordBookingNotification(any(Booking.class));
        verify(paymentProvider, never()).createPayment(anyLong(), any());
    }

    @Test
    void testSaveBooking_CapacityExceededIsBadRequest() {
        testBooking.setNumOfAdults(5);
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(anyLong(), any(), any())).thenReturn(List.of());

        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getMessage().contains("adults"));
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void saveBooking_IgnoresClientStatusAndPaymentFields() {
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_forged");
        testBooking.setId(99L);
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(anyLong(), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        assertEquals(200, response.getStatusCode());
        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(saved.capture());
        assertNull(saved.getValue().getId());
        assertEquals(BookingStatus.PENDING_PAYMENT, saved.getValue().getStatus());
        assertNull(saved.getValue().getPaymentIntentId());
    }

    @Test
    void testSaveBooking_PendingRoomRejected() {
        testRoom.setModerationStatus(RoomModerationStatus.PENDING);
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(testRoom));

        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        assertEquals(404, response.getStatusCode());
        assertEquals("Room is not available for booking", response.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
        verify(emailService, never()).sendBookingConfirmationEmail(any(Booking.class));
    }

    @Test
    void testSaveBooking_NotifiesLandlord() {
        User owner = new User();
        owner.setId(9L);
        owner.setEmail("host@example.com");
        owner.setFirstName("Host");
        owner.setLastName("Owner");
        testRoom.setOwner(owner);
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(anyLong(), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        doNothing().when(emailService).sendBookingConfirmationEmail(any(Booking.class));
        doNothing().when(emailService).sendLandlordBookingNotification(any(Booking.class));

        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        assertEquals(200, response.getStatusCode());
        verify(emailService, never()).sendBookingConfirmationEmail(any(Booking.class));
        verify(emailService, never()).sendLandlordBookingNotification(any(Booking.class));
    }

    @Test
    void testSaveBooking_RoomNotFound() {
        // Arrange
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.empty());

        // Act
        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        // Assert
        assertNotNull(response);
        assertEquals(404, response.getStatusCode());
        assertEquals("Room Not Found", response.getMessage());
        
        verify(roomRepository).findByIdForUpdate(1L);
        verify(userRepository, never()).findById(anyLong());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void testSaveBooking_UserNotFound() {
        // Arrange
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(anyLong())).thenReturn(Optional.empty());

        // Act
        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        // Assert
        assertNotNull(response);
        assertEquals(404, response.getStatusCode());
        assertEquals("User Not Found", response.getMessage());
        
        verify(roomRepository).findByIdForUpdate(1L);
        verify(userRepository).findById(1L);
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void testSaveBooking_RoomNotAvailable() {
        // Arrange
        Booking existingBooking = new Booking();
        existingBooking.setCheckInDate(LocalDate.now().plusDays(1));
        existingBooking.setCheckOutDate(LocalDate.now().plusDays(3));
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(anyLong(), any(), any())).thenReturn(List.of(existingBooking));

        // Act
        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        // Assert
        assertNotNull(response);
        assertEquals(409, response.getStatusCode());
        assertEquals("Room not Available for selected date range", response.getMessage());
        
        verify(roomRepository).findByIdForUpdate(1L);
        verify(userRepository).findById(1L);
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void saveBooking_HouseMinNightsRejected() {
        testRoom.setPropertyKind(com.armastay.entity.PropertyKind.HOUSE);
        testRoom.setMinNights(3);
        testBooking.setCheckOutDate(LocalDate.now().plusDays(2));
        when(roomRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(anyLong(), any(), any())).thenReturn(List.of());

        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        assertEquals(400, response.getStatusCode());
        assertEquals("Stay must be at least 3 nights for this house", response.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void testFindBookingByConfirmationCode_Success() {
        // Arrange
        when(bookingRepository.findDetailedByConfirmationCode(anyString())).thenReturn(Optional.of(testBooking));

        // Act
        Response response = bookingService.findBookingByConfirmationCode("ABC123");

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getBooking());
        
        verify(bookingRepository).findDetailedByConfirmationCode("ABC123");
    }

    @Test
    void findBookingByConfirmationCode_OmitsGuestContactDetails() {
        testRoom.setAddress("12 Abovyan");
        testRoom.setLatitude(40.18);
        testRoom.setLongitude(44.51);
        testUser.setFullPhoneNumber("+11234567890");
        when(bookingRepository.findDetailedByConfirmationCode("ABC123")).thenReturn(Optional.of(testBooking));

        Response response = bookingService.findBookingByConfirmationCode("ABC123");

        assertEquals(200, response.getStatusCode());
        assertEquals("ABC123", response.getBooking().getBookingConfirmationCode());
        assertNull(response.getBooking().getId());
        assertNull(response.getBooking().getUser());
        assertNull(response.getBooking().getTotalPrice());
        assertEquals(0, response.getBooking().getNumOfAdults());
        assertEquals("Standard", response.getBooking().getRoom().getRoomType());
        assertNull(response.getBooking().getRoom().getId());
        assertNull(response.getBooking().getRoom().getRoomPrice());
        assertNull(response.getBooking().getRoom().getCity());
        assertNull(response.getBooking().getRoom().getRoomPhotoUrl());
        assertNull(response.getBooking().getRoom().getAddress());
        assertNull(response.getBooking().getRoom().getLatitude());
        assertNull(response.getBooking().getRoom().getLongitude());
    }

    @Test
    void findBookingByConfirmationCode_OwnerSeesOwnIdentity() {
        when(bookingRepository.findDetailedByConfirmationCode("ABC123")).thenReturn(Optional.of(testBooking));

        Response response = bookingService.findBookingByConfirmationCode("ABC123", 1L, false);

        assertEquals(200, response.getStatusCode());
        assertEquals(1L, response.getBooking().getUser().getId());
        assertEquals("Test", response.getBooking().getUser().getFirstName());
        assertNull(response.getBooking().getUser().getEmail());
    }

    @Test
    void testFindBookingByConfirmationCode_NotFound() {
        // Arrange
        when(bookingRepository.findDetailedByConfirmationCode(anyString())).thenReturn(Optional.empty());

        // Act
        Response response = bookingService.findBookingByConfirmationCode("ABC123");

        // Assert
        assertNotNull(response);
        assertEquals(404, response.getStatusCode());
        assertEquals("Booking Not Found", response.getMessage());
        
        verify(bookingRepository).findDetailedByConfirmationCode("ABC123");
    }

    @Test
    void testGetAllBookings_Success() {
        // Arrange
        List<Booking> bookingList = List.of(testBooking);
        when(bookingRepository.findAllDetailed(any(Pageable.class))).thenReturn(new PageImpl<>(bookingList));

        // Act
        Response response = bookingService.getAllBookings();

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getBookingList());
        assertEquals(1, response.getBookingList().size());
        
        verify(bookingRepository).findAllDetailed(any(Pageable.class));
    }

    @Test
    void testCancelBooking_Success() {
        // Arrange
        when(bookingRepository.findByIdWithDetails(anyLong())).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        doNothing().when(emailService).sendBookingCancellationEmail(any(Booking.class));

        // Act
        Response response = bookingService.cancelBooking(1L, 1L, false);

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("Booking cancelled successfully", response.getMessage());
        assertEquals(com.armastay.entity.BookingStatus.CANCELLED, testBooking.getStatus());
        
        verify(bookingRepository).findByIdWithDetails(1L);
        verify(bookingRepository).save(testBooking);
        verify(bookingRepository, never()).delete(any(Booking.class));
        verify(emailService).sendBookingCancellationEmail(testBooking);
        verify(emailService, never()).sendLandlordBookingCancellation(any(Booking.class));
    }

    @Test
    void testCancelBooking_NotFound() {
        // Arrange
        when(bookingRepository.findByIdWithDetails(anyLong())).thenReturn(Optional.empty());

        // Act
        Response response = bookingService.cancelBooking(1L, 1L, false);

        // Assert
        assertNotNull(response);
        assertEquals(404, response.getStatusCode());
        assertEquals("Booking not found", response.getMessage());
        
        verify(bookingRepository).findByIdWithDetails(1L);
        verify(bookingRepository, never()).delete(any(Booking.class));
        verify(emailService, never()).sendBookingCancellationEmail(any(Booking.class));
    }

    @Test
    void cancelBooking_RefundsSucceededStripeCharge() {
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        when(paymentProvider.getCharge("pi_paid")).thenReturn(new PaymentCharge("pi_paid", "succeeded", 19400L));
        when(paymentProvider.refund("pi_paid")).thenReturn(new com.armastay.payment.PaymentRefund("re_1", 19400L, "succeeded"));
        doNothing().when(emailService).sendBookingCancellationEmail(any(Booking.class));

        Response response = bookingService.cancelBooking(1L, 1L, false);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        assertNotNull(response.getData());
        verify(paymentProvider).refund("pi_paid");
        verify(bookingRepository).save(testBooking);
    }

    @Test
    void cancelBooking_KeepsConfirmedIfStripeRefundFails() {
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_paid")).thenReturn(new PaymentCharge("pi_paid", "succeeded", 19400L));
        when(paymentProvider.refund("pi_paid")).thenThrow(new IllegalStateException("Failed to refund payment"));

        Response response = bookingService.cancelBooking(1L, 1L, false);

        assertEquals(502, response.getStatusCode());
        assertEquals(BookingStatus.CONFIRMED, testBooking.getStatus());
        verify(bookingRepository, never()).save(testBooking);
        verify(emailService, never()).sendBookingCancellationEmail(any(Booking.class));
    }

    @Test
    void cancelBooking_UnpaidHoldSkipsRefund() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setPaymentIntentId("pi_hold");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        when(paymentProvider.getCharge("pi_hold")).thenReturn(new PaymentCharge("pi_hold", "requires_payment_method", 19400L));
        doNothing().when(emailService).sendBookingCancellationEmail(any(Booking.class));

        Response response = bookingService.cancelBooking(1L, 1L, false);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        verify(paymentProvider, never()).refund(anyString());
        verify(hostThreadBookingNote).record(testBooking);
    }

    @Test
    void cancelBooking_RejectsNonOwner() {
        User other = new User();
        other.setId(2L);
        testBooking.setUser(other);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));

        Response response = bookingService.cancelBooking(1L, 1L, false);

        assertEquals(403, response.getStatusCode());
        assertEquals(BookingStatus.CONFIRMED, testBooking.getStatus());
        verify(paymentProvider, never()).refund(anyString());
        verify(bookingRepository, never()).save(any(Booking.class));
        verify(hostThreadBookingNote, never()).record(any());
    }

    @Test
    void cancelBooking_AdminCanCancelAnyBooking() {
        User other = new User();
        other.setId(2L);
        testBooking.setUser(other);
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        doNothing().when(emailService).sendBookingCancellationEmail(any(Booking.class));

        Response response = bookingService.cancelBooking(1L, 9L, true);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
    }

    @Test
    void testRoomIsAvailable_NoConflicts() {
        // Arrange
        Booking newBooking = new Booking();
        newBooking.setCheckInDate(LocalDate.now().plusDays(5));
        newBooking.setCheckOutDate(LocalDate.now().plusDays(7));

        Booking existingBooking = new Booking();
        existingBooking.setCheckInDate(LocalDate.now().plusDays(1));
        existingBooking.setCheckOutDate(LocalDate.now().plusDays(3));

        List<Booking> existingBookings = List.of(existingBooking);

        // Act
        boolean isAvailable = bookingService.roomIsAvailable(newBooking, existingBookings);

        // Assert
        assertTrue(isAvailable);
    }

    @Test
    void testRoomIsAvailable_EarlierMonthNotBlockedByLaterBooking() {
        Booking existingOctober = new Booking();
        existingOctober.setCheckInDate(LocalDate.of(2026, 10, 10));
        existingOctober.setCheckOutDate(LocalDate.of(2026, 10, 11));

        Booking septemberStay = new Booking();
        septemberStay.setCheckInDate(LocalDate.of(2026, 9, 5));
        septemberStay.setCheckOutDate(LocalDate.of(2026, 9, 7));

        assertTrue(bookingService.roomIsAvailable(septemberStay, List.of(existingOctober)));
    }

    @Test
    void testRoomIsAvailable_LaterMonthStillAllowed() {
        Booking existingOctober = new Booking();
        existingOctober.setCheckInDate(LocalDate.of(2026, 10, 10));
        existingOctober.setCheckOutDate(LocalDate.of(2026, 10, 11));

        Booking decemberStay = new Booking();
        decemberStay.setCheckInDate(LocalDate.of(2026, 12, 1));
        decemberStay.setCheckOutDate(LocalDate.of(2026, 12, 3));

        assertTrue(bookingService.roomIsAvailable(decemberStay, List.of(existingOctober)));
    }

    @Test
    void testRoomIsAvailable_CheckoutDayCanBeNextCheckIn() {
        Booking existing = new Booking();
        existing.setCheckInDate(LocalDate.of(2026, 10, 10));
        existing.setCheckOutDate(LocalDate.of(2026, 10, 11));

        Booking nextGuest = new Booking();
        nextGuest.setCheckInDate(LocalDate.of(2026, 10, 11));
        nextGuest.setCheckOutDate(LocalDate.of(2026, 10, 13));

        assertTrue(bookingService.roomIsAvailable(nextGuest, List.of(existing)));
    }

    @Test
    void testRoomIsAvailable_WithConflicts() {
        // Arrange
        Booking newBooking = new Booking();
        newBooking.setCheckInDate(LocalDate.now().plusDays(2));
        newBooking.setCheckOutDate(LocalDate.now().plusDays(4));

        Booking existingBooking = new Booking();
        existingBooking.setCheckInDate(LocalDate.now().plusDays(1));
        existingBooking.setCheckOutDate(LocalDate.now().plusDays(3));

        List<Booking> existingBookings = List.of(existingBooking);

        // Act
        boolean isAvailable = bookingService.roomIsAvailable(newBooking, existingBookings);

        // Assert
        assertFalse(isAvailable);
    }

    @Test
    void cancelledBookingDoesNotHoldDates() {
        Booking cancelled = new Booking();
        cancelled.setCheckInDate(LocalDate.of(2026, 10, 10));
        cancelled.setCheckOutDate(LocalDate.of(2026, 10, 15));
        cancelled.setStatus(com.armastay.entity.BookingStatus.CANCELLED);

        Booking request = new Booking();
        request.setCheckInDate(LocalDate.of(2026, 10, 10));
        request.setCheckOutDate(LocalDate.of(2026, 10, 15));

        assertTrue(bookingService.roomIsAvailable(request, List.of(cancelled)));
    }

    @Test
    void pendingPaymentHoldsDates() {
        Booking pending = new Booking();
        pending.setCheckInDate(LocalDate.of(2026, 10, 10));
        pending.setCheckOutDate(LocalDate.of(2026, 10, 15));
        pending.setStatus(com.armastay.entity.BookingStatus.PENDING_PAYMENT);
        pending.setCreatedAt(java.time.Instant.now());

        Booking request = new Booking();
        request.setCheckInDate(LocalDate.of(2026, 10, 10));
        request.setCheckOutDate(LocalDate.of(2026, 10, 15));

        assertFalse(bookingService.roomIsAvailable(request, List.of(pending)));
    }

    @Test
    void expiredPendingPaymentDoesNotHoldDates() {
        Booking pending = new Booking();
        pending.setCheckInDate(LocalDate.of(2026, 10, 10));
        pending.setCheckOutDate(LocalDate.of(2026, 10, 15));
        pending.setStatus(com.armastay.entity.BookingStatus.PENDING_PAYMENT);
        pending.setCreatedAt(java.time.Instant.now().minus(java.time.Duration.ofMinutes(16)));

        Booking request = new Booking();
        request.setCheckInDate(LocalDate.of(2026, 10, 10));
        request.setCheckOutDate(LocalDate.of(2026, 10, 15));

        assertTrue(bookingService.roomIsAvailable(request, List.of(pending)));
    }

    @Test
    void getAllBookingsIncludesCancelled() {
        Booking cancelled = new Booking();
        cancelled.setId(2L);
        cancelled.setStatus(com.armastay.entity.BookingStatus.CANCELLED);
        cancelled.setBookingConfirmationCode("CNL123");
        when(bookingRepository.findAllDetailed(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(testBooking, cancelled)));

        Response response = bookingService.getAllBookings();

        assertEquals(200, response.getStatusCode());
        assertEquals(2, response.getBookingList().size());
        assertTrue(response.getBookingList().stream()
                .anyMatch(booking -> booking.getStatus() == com.armastay.entity.BookingStatus.CANCELLED));
    }

    @Test
    void createCheckout_UsesServerPriceNotClientAmount() {
        Booking[] stored = new Booking[1];
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> {
            Booking booking = invocation.getArgument(0);
            if (booking.getId() == null) {
                booking.setId(9L);
            }
            stored[0] = booking;
            return booking;
        });
        when(bookingRepository.findDetailedByConfirmationCode(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(stored[0]));
        when(paymentProvider.createPayment(eq(20000L), any()))
                .thenReturn(new PaymentSession("pi_server", "secret_server"));

        PaymentIntentRequest request = new PaymentIntentRequest();
        request.setRoomId(1L);
        request.setCheckInDate(LocalDate.now().plusDays(1));
        request.setCheckOutDate(LocalDate.now().plusDays(3));
        request.setNumOfAdults(2);
        request.setNumOfChildren(1);

        Response response = bookingService.createCheckout(1L, request);

        assertEquals(200, response.getStatusCode());
        assertEquals("pi_server", ((java.util.Map<?, ?>) response.getData()).get("paymentIntentId"));
        assertEquals(20000L, ((java.util.Map<?, ?>) response.getData()).get("amountCents"));
        assertEquals(BookingStatus.PENDING_PAYMENT, stored[0].getStatus());
        verify(paymentProvider).createPayment(eq(20000L), any());
        verify(emailService, never()).sendBookingConfirmationEmail(any(Booking.class));
    }

    @Test
    void confirmPaidBooking_ConfirmsOnlyWhenStripeSucceededAndAmountMatches() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setTotalPrice(new BigDecimal("200.00"));
        testBooking.setPaymentIntentId("pi_1");
        when(bookingRepository.findDetailedByPaymentIntentId("pi_1")).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_1")).thenReturn(new PaymentCharge("pi_1", "succeeded", 20000));
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any())).thenReturn(List.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);

        Response response = bookingService.confirmPaidBooking("pi_1", 1L);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CONFIRMED, testBooking.getStatus());
        verify(emailService).sendBookingConfirmationEmail(testBooking);
        verify(hostThreadBookingNote).record(testBooking);
    }

    @Test
    void confirmPaidBooking_RejectsAmountMismatch() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setTotalPrice(new BigDecimal("200.00"));
        testBooking.setPaymentIntentId("pi_1");
        when(bookingRepository.findDetailedByPaymentIntentId("pi_1")).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_1")).thenReturn(new PaymentCharge("pi_1", "succeeded", 1));
        when(paymentProvider.refund("pi_1"))
                .thenReturn(new com.armastay.payment.PaymentRefund("re_mismatch", 1L, "succeeded"));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);

        Response response = bookingService.confirmPaidBooking("pi_1", 1L);

        assertEquals(400, response.getStatusCode());
        assertEquals("Payment amount does not match booking total", response.getMessage());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        verify(paymentProvider).refund("pi_1");
        verify(emailService, never()).sendBookingConfirmationEmail(any(Booking.class));
        verify(bookingRepository).save(testBooking);
    }

    @Test
    void confirmPaidBooking_RejectsUnpaidIntent() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setTotalPrice(new BigDecimal("200.00"));
        testBooking.setPaymentIntentId("pi_1");
        when(bookingRepository.findDetailedByPaymentIntentId("pi_1")).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_1")).thenReturn(new PaymentCharge("pi_1", "requires_payment_method", 20000));

        Response response = bookingService.confirmPaidBooking("pi_1", 1L);

        assertEquals(400, response.getStatusCode());
        assertEquals("Payment has not succeeded", response.getMessage());
        assertEquals(BookingStatus.PENDING_PAYMENT, testBooking.getStatus());
    }

    @Test
    void saveBooking_SecondOverlappingStayReturns409() {
        Booking first = new Booking();
        first.setId(11L);
        first.setStatus(BookingStatus.CONFIRMED);
        first.setCheckInDate(LocalDate.now().plusDays(1));
        first.setCheckOutDate(LocalDate.now().plusDays(3));
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any()))
                .thenReturn(List.of())
                .thenReturn(List.of(first));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);

        Response firstResponse = bookingService.saveBooking(1L, 1L, testBooking);
        Response secondResponse = bookingService.saveBooking(1L, 1L, testBooking);

        assertEquals(200, firstResponse.getStatusCode());
        assertEquals(409, secondResponse.getStatusCode());
        assertEquals("Room not Available for selected date range", secondResponse.getMessage());
        verify(roomRepository, times(2)).findByIdForUpdate(1L);
    }

    @Test
    void saveBooking_HostClosedDatesReturn409() {
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any())).thenReturn(List.of());
        when(stayBlockRepository.existsOverlapping(
                eq(1L), eq(testBooking.getCheckInDate()), eq(testBooking.getCheckOutDate())
        )).thenReturn(true);

        Response response = bookingService.saveBooking(1L, 1L, testBooking);

        assertEquals(409, response.getStatusCode());
        assertEquals("Room not Available for selected date range", response.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void confirmPaidBooking_RejectsOverlapWithExistingConfirmed() {
        Booking confirmed = new Booking();
        confirmed.setId(22L);
        confirmed.setStatus(BookingStatus.CONFIRMED);
        confirmed.setCheckInDate(testBooking.getCheckInDate());
        confirmed.setCheckOutDate(testBooking.getCheckOutDate());
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setTotalPrice(new BigDecimal("200.00"));
        testBooking.setPaymentIntentId("pi_1");
        when(bookingRepository.findDetailedByPaymentIntentId("pi_1")).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_1")).thenReturn(new PaymentCharge("pi_1", "succeeded", 20000));
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any())).thenReturn(List.of(testBooking, confirmed));
        when(paymentProvider.refund("pi_1")).thenReturn(new com.armastay.payment.PaymentRefund("re_1", 20000L, "succeeded"));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);

        Response response = bookingService.confirmPaidBooking("pi_1", 1L);

        assertEquals(409, response.getStatusCode());
        assertEquals("Room not Available for selected date range", response.getMessage());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        verify(paymentProvider).refund("pi_1");
        verify(emailService, never()).sendBookingConfirmationEmail(any(Booking.class));
        verify(bookingRepository).save(testBooking);
    }

    @Test
    void abandonCheckout_ReleasesUnpaidHoldForOwner() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setUser(testUser);
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(testBooking)).thenReturn(testBooking);

        Response response = bookingService.abandonCheckout(1L, 1L);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        verify(paymentProvider, never()).refund(anyString());
        verify(emailService, never()).sendBookingConfirmationEmail(any(Booking.class));
    }

    @Test
    void abandonCheckout_DoesNotCancelConfirmedStay() {
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setUser(testUser);
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));

        Response response = bookingService.abandonCheckout(1L, 1L);

        assertEquals(409, response.getStatusCode());
        assertEquals(BookingStatus.CONFIRMED, testBooking.getStatus());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void abandonCheckout_RejectsOtherUser() {
        User other = new User();
        other.setId(99L);
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setUser(other);
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));

        Response response = bookingService.abandonCheckout(1L, 1L);

        assertEquals(404, response.getStatusCode());
        assertEquals(BookingStatus.PENDING_PAYMENT, testBooking.getStatus());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void createCheckout_ReusesOwnPendingAndCancelsDuplicate() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setCreatedAt(java.time.Instant.now());
        testBooking.calculateTotalNumberOfGuest();
        Booking duplicate = new Booking();
        duplicate.setId(8L);
        duplicate.setRoom(testRoom);
        duplicate.setUser(testUser);
        duplicate.setCheckInDate(testBooking.getCheckInDate());
        duplicate.setCheckOutDate(testBooking.getCheckOutDate());
        duplicate.setStatus(BookingStatus.PENDING_PAYMENT);
        duplicate.setCreatedAt(java.time.Instant.now().minusSeconds(30));
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(bookingRepository.findPendingOverlapsForUser(eq(1L), eq(1L), any(), any())).thenReturn(List.of(testBooking, duplicate));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(paymentProvider.createPayment(eq(20000L), any()))
                .thenReturn(new PaymentSession("pi_reuse", "secret_reuse"));

        PaymentIntentRequest request = new PaymentIntentRequest();
        request.setRoomId(1L);
        request.setCheckInDate(testBooking.getCheckInDate());
        request.setCheckOutDate(testBooking.getCheckOutDate());
        request.setNumOfAdults(2);
        request.setNumOfChildren(1);

        Response response = bookingService.createCheckout(1L, request);

        assertEquals(200, response.getStatusCode());
        assertEquals(1L, ((java.util.Map<?, ?>) response.getData()).get("bookingId"));
        assertEquals(BookingStatus.PENDING_PAYMENT, testBooking.getStatus());
        assertEquals(BookingStatus.CANCELLED, duplicate.getStatus());
        verify(paymentProvider).createPayment(eq(20000L), any());
        verify(bookingRepository, never()).findDetailedByConfirmationCode(anyString());
    }

    @Test
    void abandonCheckout_CancelsOverlappingUnpaidDuplicates() {
        testBooking.setStatus(BookingStatus.CANCELLED);
        testBooking.setUser(testUser);
        Booking leftover = new Booking();
        leftover.setId(8L);
        leftover.setRoom(testRoom);
        leftover.setUser(testUser);
        leftover.setCheckInDate(testBooking.getCheckInDate());
        leftover.setCheckOutDate(testBooking.getCheckOutDate());
        leftover.setStatus(BookingStatus.PENDING_PAYMENT);
        leftover.setCreatedAt(java.time.Instant.now());
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.findPendingOverlapsForUser(eq(1L), eq(1L), any(), any())).thenReturn(List.of(testBooking, leftover));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Response response = bookingService.abandonCheckout(1L, 1L);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CANCELLED, leftover.getStatus());
    }

    @Test
    void confirmPaidBooking_AlreadyCancelledIsIdempotent() {
        testBooking.setStatus(BookingStatus.CANCELLED);
        testBooking.setPaymentIntentId("pi_1");
        when(bookingRepository.findDetailedByPaymentIntentId("pi_1")).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_1")).thenReturn(new PaymentCharge("pi_1", "canceled", 20000));

        Response response = bookingService.confirmPaidBooking("pi_1", null);

        assertEquals(200, response.getStatusCode());
        assertEquals("Booking is cancelled", response.getMessage());
        verify(paymentProvider, never()).refund(anyString());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void confirmPaidBooking_RefundsWhenCancelledBookingWasPaid() {
        testBooking.setStatus(BookingStatus.CANCELLED);
        testBooking.setPaymentIntentId("pi_1");
        when(bookingRepository.findDetailedByPaymentIntentId("pi_1")).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_1")).thenReturn(new PaymentCharge("pi_1", "succeeded", 20000));
        when(paymentProvider.refund("pi_1"))
                .thenReturn(new com.armastay.payment.PaymentRefund("re_cancel", 20000L, "succeeded"));

        Response response = bookingService.confirmPaidBooking("pi_1", null);

        assertEquals(200, response.getStatusCode());
        assertEquals("Booking is cancelled", response.getMessage());
        verify(paymentProvider).refund("pi_1");
    }

    @Test
    void expireStalePendingPayments_ConfirmsPaidHoldWhenDatesAreStillFree() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setCreatedAt(java.time.Instant.now().minusSeconds(3600)); // really past its hold
        testBooking.setPaymentIntentId("pi_stale");
        testBooking.calculateTotalNumberOfGuest();
        testBooking.calculateTotalPrice();
        when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(testBooking));
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.findDetailedByPaymentIntentId("pi_stale")).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_stale")).thenReturn(new PaymentCharge("pi_stale", "succeeded", 20000));
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);

        bookingService.expireStalePendingPayments();

        assertEquals(BookingStatus.CONFIRMED, testBooking.getStatus());
        verify(paymentProvider, never()).refund(anyString());
        verify(paymentProvider, never()).cancelOpenPayment(anyString());
    }

    @Test
    void cancelBooking_RouteLegIsCancelledOnlyThroughItsRoute() {
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setItineraryId(7L);
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));

        Response response = bookingService.cancelBooking(1L, testUser.getId(), true);

        assertEquals(409, response.getStatusCode());
        assertEquals(BookingStatus.CONFIRMED, testBooking.getStatus());
        verify(paymentProvider, never()).refund(anyString());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void expireStalePendingPayments_SkipsRouteLegs() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setItineraryId(42L);
        when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(testBooking));

        bookingService.expireStalePendingPayments();

        assertEquals(BookingStatus.PENDING_PAYMENT, testBooking.getStatus(), "a route leg expires only with its route");
        verify(bookingRepository, never()).findByIdWithDetails(anyLong());
        verify(bookingRepository, never()).save(any(Booking.class));
        verify(paymentProvider, never()).cancelOpenPayment(anyString());
    }

    @Test
    void expireStalePendingPayments_RefundsPaidHoldWhenDatesWereTaken() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setCreatedAt(java.time.Instant.now().minusSeconds(3600)); // really past its hold
        testBooking.setPaymentIntentId("pi_stale");
        testBooking.calculateTotalNumberOfGuest();
        testBooking.calculateTotalPrice();
        Booking other = new Booking();
        other.setId(2L);
        other.setCheckInDate(testBooking.getCheckInDate());
        other.setCheckOutDate(testBooking.getCheckOutDate());
        other.setStatus(BookingStatus.CONFIRMED);
        when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(testBooking));
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.findDetailedByPaymentIntentId("pi_stale")).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_stale")).thenReturn(new PaymentCharge("pi_stale", "succeeded", 20000));
        when(paymentProvider.refund("pi_stale"))
                .thenReturn(new com.armastay.payment.PaymentRefund("re_exp", 20000L, "succeeded"));
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any())).thenReturn(List.of(other));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);

        bookingService.expireStalePendingPayments();

        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        verify(paymentProvider).refund("pi_stale");
    }

    @Test
    void createCheckout_HoldForOtherDatesIsReleasedNotReused() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setCreatedAt(java.time.Instant.now());
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(bookingRepository.findPendingOverlapsForUser(eq(1L), eq(1L), any(), any())).thenReturn(List.of(testBooking));
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any())).thenReturn(List.of());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> {
            Booking saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(5L);
            }
            return saved;
        });
        when(bookingRepository.findDetailedByConfirmationCode(anyString())).thenAnswer(invocation -> {
            Booking fresh = new Booking();
            fresh.setId(5L);
            fresh.setRoom(testRoom);
            fresh.setCheckInDate(testBooking.getCheckInDate().plusDays(1));
            fresh.setCheckOutDate(testBooking.getCheckOutDate().plusDays(2));
            fresh.setNumOfAdults(1);
            fresh.calculateTotalPrice();
            return Optional.of(fresh);
        });
        when(paymentProvider.createPayment(anyLong(), any())).thenReturn(new PaymentSession("pi_new", "secret_new"));

        PaymentIntentRequest request = new PaymentIntentRequest();
        request.setRoomId(1L);
        request.setCheckInDate(testBooking.getCheckInDate().plusDays(1));
        request.setCheckOutDate(testBooking.getCheckOutDate().plusDays(2));
        request.setNumOfAdults(1);
        request.setNumOfChildren(0);

        Response response = bookingService.createCheckout(1L, request);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        assertEquals(5L, ((java.util.Map<?, ?>) response.getData()).get("bookingId"));
    }

    @Test
    void createCheckout_ReusedHoldStillChecksCapacity() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setCreatedAt(java.time.Instant.now());
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(bookingRepository.findPendingOverlapsForUser(eq(1L), eq(1L), any(), any())).thenReturn(List.of(testBooking));

        PaymentIntentRequest request = new PaymentIntentRequest();
        request.setRoomId(1L);
        request.setCheckInDate(testBooking.getCheckInDate());
        request.setCheckOutDate(testBooking.getCheckOutDate());
        request.setNumOfAdults(10);
        request.setNumOfChildren(0);

        Response response = bookingService.createCheckout(1L, request);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getMessage().contains("adults"));
        verify(paymentProvider, never()).createPayment(anyLong(), any());
    }

    @Test
    void cancelBooking_GuestCannotCancelOnceTheStayStarted() {
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        testBooking.setCheckInDate(LocalDate.now(java.time.ZoneId.of("Asia/Yerevan")));
        testBooking.setCheckOutDate(testBooking.getCheckInDate().plusDays(2));
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));

        Response response = bookingService.cancelBooking(1L, 1L, false);

        assertEquals(409, response.getStatusCode());
        assertEquals(BookingStatus.CONFIRMED, testBooking.getStatus());
        verify(paymentProvider, never()).refund(anyString());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void cancelBooking_ModeratePolicyRefundsHalfCloseToCheckIn() {
        testRoom.setCancellationPolicy(com.armastay.entity.CancellationPolicy.MODERATE);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        when(paymentProvider.getCharge("pi_paid")).thenReturn(new PaymentCharge("pi_paid", "succeeded", 20000L));
        when(paymentProvider.refund("pi_paid", 10000L, "booking-1-cancel"))
                .thenReturn(new com.armastay.payment.PaymentRefund("re_half", 10000L, "succeeded"));

        Response response = bookingService.cancelBooking(1L, 1L, false);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        verify(paymentProvider).refund("pi_paid", 10000L, "booking-1-cancel");
        verify(paymentProvider, never()).refund("pi_paid");
    }

    @Test
    void cancelBooking_StrictPolicyLateCancelKeepsPayment() {
        testRoom.setCancellationPolicy(com.armastay.entity.CancellationPolicy.STRICT);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);

        Response response = bookingService.cancelBooking(1L, 1L, false);

        assertEquals(200, response.getStatusCode());
        assertEquals("Booking cancelled. No refund under the cancellation policy.", response.getMessage());
        verify(paymentProvider, never()).refund(anyString());
        verify(paymentProvider, never()).refund(anyString(), anyLong(), anyString());
    }

    @Test
    void anUnreadablePaymentAsksStripeToSendTheWebhookAgain() {
        testBooking.setPaymentIntentId("pi_1");
        when(bookingRepository.findDetailedByPaymentIntentId("pi_1")).thenReturn(Optional.of(testBooking));
        assertEquals(502, bookingService.confirmPaidBooking("pi_1", null).getStatusCode(), "an open hold");

        testBooking.setStatus(BookingStatus.CANCELLED);
        assertEquals(502, bookingService.confirmPaidBooking("pi_1", null).getStatusCode(), "a late payment is not forgotten");
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
    }

    @Test
    void aHalfRefundAfterAMoveCountsFromTheNewPrice() {
        testRoom.setCancellationPolicy(com.armastay.entity.CancellationPolicy.MODERATE);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        testBooking.setTotalPrice(new BigDecimal("150.00")); // 200 paid, 50 already refunded by the move
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        when(paymentProvider.getCharge("pi_paid")).thenReturn(new PaymentCharge("pi_paid", "succeeded", 20000L));

        assertEquals(200, bookingService.cancelBooking(1L, 1L, false).getStatusCode());
        verify(paymentProvider).refund("pi_paid", 7500L, "booking-1-cancel");
    }

    @Test
    void cancellingAnUnpaidBookingClosesItsPayment() {
        testBooking.setPaymentIntentId("pi_open");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        when(paymentProvider.getCharge("pi_open")).thenReturn(new PaymentCharge("pi_open", "requires_payment_method", 20000L));

        assertEquals(200, bookingService.cancelBooking(1L, 1L, false).getStatusCode());
        verify(paymentProvider).cancelOpenPayment("pi_open");
    }

    @Test
    void anUnpaidBookingStaysWhenItsPaymentCannotBeClosed() {
        testBooking.setPaymentIntentId("pi_open");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        org.mockito.Mockito.doThrow(new IllegalStateException("has just succeeded")).when(paymentProvider).cancelOpenPayment("pi_open");

        assertEquals(502, bookingService.cancelBooking(1L, 1L, false).getStatusCode());
        assertEquals(BookingStatus.PENDING_PAYMENT, testBooking.getStatus());
    }

    @Test
    void createCheckout_AHoldIsNotReusedForAListingThatIsNoLongerApproved() {
        testRoom.setModerationStatus(RoomModerationStatus.PENDING);
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));

        assertEquals(400, bookingService.createCheckout(1L, checkoutOfTestBooking(1)).getStatusCode());
        verify(paymentProvider, never()).createPayment(anyLong(), any());
    }

    @Test
    void createCheckout_AHoldKeepsItsGuestsWhenTheOldPaymentCannotBeClosed() {
        testBooking.setPaymentIntentId("pi_old");
        testBooking.setCreatedAt(java.time.Instant.now());
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(testRoom));
        when(bookingRepository.findPendingOverlapsForUser(eq(1L), eq(1L), any(), any())).thenReturn(List.of(testBooking));

        assertEquals(500, bookingService.createCheckout(1L, checkoutOfTestBooking(1)).getStatusCode()); // Stripe cannot be read
        assertEquals(2, testBooking.getNumOfAdults(), "the price was counted for two");
        assertEquals("pi_old", testBooking.getPaymentIntentId());
    }

    private com.armastay.dto.PaymentIntentRequest checkoutOfTestBooking(int adults) {
        com.armastay.dto.PaymentIntentRequest request = new com.armastay.dto.PaymentIntentRequest();
        request.setRoomId(1L);
        request.setCheckInDate(testBooking.getCheckInDate());
        request.setCheckOutDate(testBooking.getCheckOutDate());
        request.setNumOfAdults(adults);
        return request;
    }

    @Test
    void afterAHalfRefundNeitherConfirmNorAbandonTouchesTheMoneyAgain() {
        testRoom.setCancellationPolicy(com.armastay.entity.CancellationPolicy.MODERATE);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.findDetailedByPaymentIntentId("pi_paid")).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        when(paymentProvider.getCharge("pi_paid")).thenReturn(new PaymentCharge("pi_paid", "succeeded", 20000L));
        assertEquals(200, bookingService.cancelBooking(1L, 1L, false).getStatusCode());

        assertEquals("Booking is cancelled", bookingService.confirmPaidBooking("pi_paid", 1L).getMessage());
        assertEquals("Booking is cancelled", bookingService.confirmPaidBooking("pi_paid", null).getMessage());
        assertEquals(200, bookingService.abandonCheckout(1L, 1L).getStatusCode());

        verify(paymentProvider).refund("pi_paid", 10000L, "booking-1-cancel");
        verify(paymentProvider, never()).refund(anyString());
    }

    @Test
    void cancelBooking_AdminRefundsInFullDespiteStrictPolicy() {
        testRoom.setCancellationPolicy(com.armastay.entity.CancellationPolicy.STRICT);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        when(paymentProvider.getCharge("pi_paid")).thenReturn(new PaymentCharge("pi_paid", "succeeded", 20000L));
        when(paymentProvider.refund("pi_paid"))
                .thenReturn(new com.armastay.payment.PaymentRefund("re_full", 20000L, "succeeded"));

        Response response = bookingService.cancelBooking(1L, 9L, true);

        assertEquals(200, response.getStatusCode());
        verify(paymentProvider).refund("pi_paid");
    }

    @Test
    void expireStalePendingPayments_CancelsOpenUnpaidIntent() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setCreatedAt(java.time.Instant.now().minusSeconds(3600)); // really past its hold
        testBooking.setPaymentIntentId("pi_open");
        when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(testBooking));
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_open"))
                .thenReturn(new PaymentCharge("pi_open", "requires_payment_method", 20000));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);

        bookingService.expireStalePendingPayments();

        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        verify(paymentProvider).cancelOpenPayment("pi_open");
        verify(paymentProvider, never()).refund(anyString());
    }

    @Test
    void expireStalePendingPayments_SkipsWhenStripeCannotBeRead() {
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setPaymentIntentId("pi_unknown");
        when(bookingRepository.findByStatusAndCreatedAtBefore(eq(BookingStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(testBooking));
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(paymentProvider.getCharge("pi_unknown")).thenReturn(null);

        bookingService.expireStalePendingPayments();

        assertEquals(BookingStatus.PENDING_PAYMENT, testBooking.getStatus());
        verify(bookingRepository, never()).save(any(Booking.class));
        verify(paymentProvider, never()).refund(anyString());
    }

    @Test
    void cancelByHost_RefundsGuestInFullOnOwnListing() {
        User host = new User();
        host.setId(7L);
        host.setEmail("host@example.com");
        testRoom.setOwner(host);
        testRoom.setCancellationPolicy(com.armastay.entity.CancellationPolicy.STRICT);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setPaymentIntentId("pi_paid");
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(testBooking);
        when(paymentProvider.getCharge("pi_paid")).thenReturn(new PaymentCharge("pi_paid", "succeeded", 20000L));
        when(paymentProvider.refund("pi_paid"))
                .thenReturn(new com.armastay.payment.PaymentRefund("re_host", 20000L, "succeeded"));

        Response response = bookingService.cancelByHost(1L, 7L);

        assertEquals(200, response.getStatusCode());
        assertEquals(BookingStatus.CANCELLED, testBooking.getStatus());
        verify(paymentProvider).refund("pi_paid");
        verify(emailService).sendBookingCancellationEmail(testBooking);
    }

    @Test
    void cancelByHost_OtherHostsBookingLooksMissing() {
        User host = new User();
        host.setId(7L);
        testRoom.setOwner(host);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));

        Response response = bookingService.cancelByHost(1L, 99L);

        assertEquals(404, response.getStatusCode());
        assertEquals(BookingStatus.CONFIRMED, testBooking.getStatus());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void cancelByHost_FinishedStayIsRefused() {
        User host = new User();
        host.setId(7L);
        testRoom.setOwner(host);
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setCheckInDate(LocalDate.now().minusDays(5));
        testBooking.setCheckOutDate(LocalDate.now().minusDays(2));
        when(bookingRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(testBooking));

        Response response = bookingService.cancelByHost(1L, 7L);

        assertEquals(409, response.getStatusCode());
        verify(paymentProvider, never()).refund(anyString());
    }
}
