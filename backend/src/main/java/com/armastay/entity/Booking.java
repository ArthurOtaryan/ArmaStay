package com.armastay.entity;


import com.armastay.pricing.StayPricePolicy;
import com.armastay.pricing.StayPricePolicy.StayQuote;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.Instant;
import java.time.LocalDate;
import java.math.BigDecimal;

@Data
@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "check in date is required")
    private LocalDate checkInDate;

    // No @Future here: it ran on every save, so a finished stay could not be updated (cancel, notes).
    // "Check-out in the future" is a creation rule: CreateBookingRequest and BookingService.requireStayDates.
    private LocalDate checkOutDate;

    @Min(value = 1, message = "Number of adults must not be less that 1")
    private int numOfAdults;

    @Min(value = 0, message = "Number of children must not be less that 0")
    private int numOfChildren;

    private int totalNumOfGuest;

    private String bookingConfirmationCode;
    
    private BigDecimal totalPrice;
    
    private BigDecimal discount;

    @Column(name = "payment_intent_id")
    private String paymentIntentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32, columnDefinition = "VARCHAR(32)")
    private BookingStatus status = BookingStatus.PENDING_PAYMENT;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    /** Set once, when the booking became CONFIRMED. A cancelled booking with a value has its money settled (V42). */
    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    /** The event the guest travels for (optional). */
    @Column(name = "linked_event_id")
    private Long linkedEventId;

    /** Snapshot of the listing's event protection flag when the booking was made. */
    @Column(name = "event_protected", nullable = false)
    private boolean eventProtected;

    /** The route this booking is one leg of (RTE). The ordinary hold expiry skips it; routes expire as a whole. */
    @Column(name = "itinerary_id")
    private Long itineraryId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private Room room;

    /** Every change goes through here, so no confirmed booking can be cancelled without keeping {@code confirmedAt}. */
    public void setStatus(BookingStatus status) {
        if (confirmedAt == null && (status == BookingStatus.CONFIRMED || this.status == BookingStatus.CONFIRMED)) {
            confirmedAt = Instant.now();
        }
        this.status = status;
    }

    public void calculateTotalNumberOfGuest() {
        this.totalNumOfGuest = this.numOfAdults + this.numOfChildren;
    }

    public void setNumOfAdults(int numOfAdults) {
        this.numOfAdults = numOfAdults;
        calculateTotalNumberOfGuest();
    }

    public void setNumOfChildren(int numOfChildren) {
        this.numOfChildren = numOfChildren;
        calculateTotalNumberOfGuest();
    }

    public void setCheckOutDate(LocalDate checkOutDate) {
        if (checkOutDate != null && checkInDate != null && !checkOutDate.isAfter(checkInDate)) {
            throw new IllegalArgumentException("Check-out date must be after check-in date");
        }
        this.checkOutDate = checkOutDate;
    }
    
    public boolean occupiesDates() {
        BookingStatus current = this.status != null ? this.status : BookingStatus.CONFIRMED;
        return current.occupiesDates(this.createdAt, Instant.now());
    }

    public void calculateTotalPrice() {
        if (this.room != null && this.checkInDate != null && this.checkOutDate != null) {
            StayQuote quote = StayPricePolicy.quote(
                    this.room.getRoomPrice(),
                    this.checkInDate,
                    this.checkOutDate,
                    this.totalNumOfGuest
            );
            if (quote != null) {
                this.discount = quote.discount();
                this.totalPrice = quote.total();
            }
        }
    }

    /** Total from per-night prices (accepted event prices included); same discount rule as above. */
    public void calculateTotalPrice(java.util.List<BigDecimal> nightlyPrices) {
        StayQuote quote = StayPricePolicy.quote(nightlyPrices, this.totalNumOfGuest);
        if (quote != null) {
            this.discount = quote.discount();
            this.totalPrice = quote.total();
        }
    }

    @Override
    public String toString() {
        return "Booking{" +
                "id=" + id +
                ", checkInDate=" + checkInDate +
                ", checkOutDate=" + checkOutDate +
                ", numOfAdults=" + numOfAdults +
                ", numOfChildren=" + numOfChildren +
                ", totalNumOfGuest=" + totalNumOfGuest +
                ", bookingConfirmationCode='" + bookingConfirmationCode + '\'' +
                ", totalPrice=" + totalPrice +
                ", discount=" + discount +
                ", status=" + status +
                '}';
    }
}
