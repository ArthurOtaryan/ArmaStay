package com.armastay.routes;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.Itinerary;
import com.armastay.entity.ItineraryLeg;
import com.armastay.entity.User;
import com.armastay.repository.UserRepository;
import com.armastay.service.interfaces.IBookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

/**
 * Rollback scene (RTE-7, dev only — {@code routes.demo.enabled}). A route booked with "take the middle stop" is
 * armed; while the saga holds it, right before the middle leg another demo guest books that listing through the
 * ordinary BookingService. The middle hold then fails for real and the saga compensates the legs already held —
 * nothing is faked, only the timing is staged. Switched off, {@link #arm} does nothing.
 */
@Component
public class RouteDemoTrap {

    private static final Logger log = LoggerFactory.getLogger(RouteDemoTrap.class);

    private final UserRepository userRepository;
    private final IBookingService bookingService;
    private final boolean enabled;
    private final Set<Long> armed = ConcurrentHashMap.newKeySet();

    public RouteDemoTrap(UserRepository userRepository, @Lazy IBookingService bookingService,
                         @Value("${routes.demo.enabled:false}") boolean enabled) {
        this.userRepository = userRepository;
        this.bookingService = bookingService;
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public void arm(Long itineraryId) {
        if (enabled && itineraryId != null) {
            armed.add(itineraryId);
        }
    }

    /** The middle stop: 2 of 3, 2 of 2, 3 of 4. */
    static int middle(int legCount) {
        return legCount / 2 + 1;
    }

    /** Called by the saga before each leg hold. */
    public void beforeHold(Itinerary itinerary, ItineraryLeg leg, int legCount) {
        if (!enabled || itinerary == null || leg.getSeq() != middle(legCount) || !armed.remove(itinerary.getId())) {
            return;
        }
        Optional<User> other = otherGuest(itinerary.getGuestId());
        if (other.isEmpty()) {
            log.warn("Rollback scene: no other demo guest to take leg {} of route {}", leg.getSeq(), itinerary.getId());
            return;
        }
        Booking request = new Booking();
        request.setCheckInDate(leg.getCheckIn());
        request.setCheckOutDate(leg.getCheckOut());
        request.setNumOfAdults(1);
        request.setNumOfChildren(0);
        Response taken = bookingService.saveBooking(leg.getRoomId(), other.get().getId(), request);
        log.info("Rollback scene: {} took room {} ({} → {}) during route {}: {}", other.get().getEmail(), leg.getRoomId(),
                leg.getCheckIn(), leg.getCheckOut(), itinerary.getId(), taken == null ? "no answer" : taken.getMessage());
    }

    private Optional<User> otherGuest(Long guestId) {
        return IntStream.rangeClosed(2, 10)
                .mapToObj(i -> userRepository.findByEmail("seed.user%02d@armastay.local".formatted(i)))
                .flatMap(Optional::stream)
                .filter(user -> !user.getId().equals(guestId))
                .findFirst();
    }
}
