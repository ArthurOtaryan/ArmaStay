package com.armastay.db;

import com.armastay.dto.PaymentIntentRequest;
import com.armastay.dto.PriceSuggestionDTO;
import com.armastay.dto.Response;
import com.armastay.entity.AudienceScope;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventStatus;
import com.armastay.entity.PriceAdjustmentStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.payment.PaymentSession;
import com.armastay.pricing.PriceSuggestionService;
import com.armastay.repository.EventRepository;
import com.armastay.repository.PriceAdjustmentRepository;
import com.armastay.service.interfaces.IBookingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Whole path on MySQL: approved event → suggestion → the host accepts one night → the booking total and
 * the Stripe amount use that night's price; the other night keeps the base price.
 */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class PriceSuggestionsDbTest extends MySqlDbTestBase {

    @Autowired
    private PriceSuggestionService priceSuggestionService;

    @Autowired
    private PriceAdjustmentRepository adjustmentRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private IBookingService bookingService;

    @Test
    @SuppressWarnings("unchecked")
    void acceptedEventPriceReachesTheBookingTotalAndStripe() {
        User host = guest("host");
        host.setRole("LANDLORD");
        userRepository.save(host);
        Room room = listing("Ijevan", PropertyKind.HOUSE, "House", "100.00", 40.8756, 45.1492);
        room.setOwner(host);
        room.setMinNights(1);
        roomRepository.save(room);

        LocalDate show = LocalDate.now().plusDays(20);
        Event event = new Event();
        event.setTitle("Ijevan Stadium Show " + System.nanoTime());
        event.setTitleNormalized(event.getTitle().toLowerCase());
        event.setCategory(EventCategory.CONCERT);
        event.setStartsOn(show);
        event.setEndsOn(show);
        event.setCity("Ijevan");
        event.setLatitude(40.8756);
        event.setLongitude(45.1492);
        event.setPopularity(5);
        event.setAudienceScope(AudienceScope.INTERNATIONAL);
        event.setExpectedAttendance(8000);
        event.setSourceUrl("https://example.am/show");
        event.setStatus(EventStatus.APPROVED);
        eventRepository.save(event);

        priceSuggestionService.run();

        List<PriceSuggestionDTO> suggestions = (List<PriceSuggestionDTO>) priceSuggestionService.list(host, room.getId(), "ru").getData();
        PriceSuggestionDTO showNight = suggestions.stream().filter(s -> s.getStayDate().equals(show)).findFirst().orElseThrow();
        assertEquals(2, suggestions.size(), "the evening before and the show night");
        assertTrue(showNight.getMultiplier().compareTo(BigDecimal.ONE) > 0);
        assertTrue(showNight.getMultiplier().compareTo(new BigDecimal("1.40")) <= 0, "cap");
        assertTrue(showNight.getReasonText().contains("км от объекта"), showNight.getReasonText());
        assertEquals(403, priceSuggestionService.list(guest("stranger"), room.getId(), "en").getStatusCode());

        assertEquals(200, priceSuggestionService.decide(host, room.getId(), showNight.getId(), true).getStatusCode());
        priceSuggestionService.run();
        assertEquals(PriceAdjustmentStatus.ACCEPTED, adjustmentRepository.findById(showNight.getId()).orElseThrow().getStatus(),
                "a rerun never overwrites the host's decision");

        when(paymentProvider.createPayment(anyLong(), anyMap())).thenReturn(new PaymentSession("pi_event_" + room.getId(), "secret"));
        PaymentIntentRequest request = new PaymentIntentRequest();
        request.setRoomId(room.getId());
        request.setCheckInDate(show);
        request.setCheckOutDate(show.plusDays(2));
        request.setNumOfAdults(1);
        Response checkout = bookingService.createCheckout(guest("payer").getId(), request);

        assertEquals(200, checkout.getStatusCode(), checkout.getMessage());
        long expectedCents = showNight.getSuggestedPrice().add(new BigDecimal("100.00")).movePointRight(2).longValueExact();
        verify(paymentProvider).createPayment(eq(expectedCents), anyMap());
    }
}
