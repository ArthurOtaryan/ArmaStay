package com.armastay.pricing;

import com.armastay.entity.PriceAdjustment;
import com.armastay.entity.PriceAdjustmentStatus;
import com.armastay.payment.MoneyCents;
import com.armastay.repository.PriceAdjustmentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NightlyPricingTest {

    private static final LocalDate IN = LocalDate.of(2026, 11, 27);

    @ParameterizedTest
    @CsvSource({"99.99,1,1", "99.99,3,4", "120.00,7,2", "45.50,30,6", "0.01,1,1", "333.33,3,5"})
    void withoutAdjustmentsThePerNightQuoteIsIdenticalToTheOldOne(String price, int nights, int guests) {
        BigDecimal nightly = new BigDecimal(price);
        StayPricePolicy.StayQuote old = StayPricePolicy.quote(nightly, IN, IN.plusDays(nights), guests);
        StayPricePolicy.StayQuote perNight = StayPricePolicy.quote(Collections.nCopies(nights, nightly), guests);

        assertEquals(old, perNight);
        assertEquals(MoneyCents.fromMajor(old.total()), MoneyCents.fromMajor(perNight.total()), "same Stripe amount");
    }

    @Test
    void acceptedEventNightsAndTheGroupDiscount() {
        List<BigDecimal> nights = List.of(new BigDecimal("100.00"), new BigDecimal("125.00"), new BigDecimal("100.00"));

        StayPricePolicy.StayQuote small = StayPricePolicy.quote(nights, 2);
        StayPricePolicy.StayQuote group = StayPricePolicy.quote(nights, 4);

        assertEquals(new BigDecimal("325.00"), small.subtotal());
        assertEquals(new BigDecimal("325.00"), small.total());
        assertEquals(new BigDecimal("16.25"), group.discount());
        assertEquals(new BigDecimal("308.75"), group.total());
        assertEquals(30875L, MoneyCents.fromMajor(group.total()));
        assertNull(StayPricePolicy.quote(List.of(), 2));
    }

    @Test
    void resolverAppliesOnlyAcceptedMultipliersToTheCurrentBasePrice() {
        PriceAdjustmentRepository repository = mock(PriceAdjustmentRepository.class);
        PriceAdjustment accepted = new PriceAdjustment();
        accepted.setRoomId(9L);
        accepted.setStayDate(IN.plusDays(1));
        accepted.setMultiplier(new BigDecimal("1.25"));
        accepted.setStatus(PriceAdjustmentStatus.ACCEPTED);
        when(repository.findAccepted(eq(9L), any(), any())).thenReturn(List.of(accepted));
        NightlyPriceResolver resolver = new NightlyPriceResolver(repository);

        List<NightlyPriceResolver.Night> nights = resolver.nights(9L, new BigDecimal("99.99"), IN, IN.plusDays(3));

        assertEquals(3, nights.size());
        assertEquals(new BigDecimal("99.99"), nights.get(0).price());
        assertEquals(new BigDecimal("124.99"), nights.get(1).price(), "99.99 × 1.25 = 124.9875 → 124.99");
        assertTrue(nights.get(1).adjusted());
        assertEquals(new BigDecimal("99.99"), nights.get(2).price());
        assertTrue(resolver.nights(9L, new BigDecimal("50"), IN, IN).isEmpty());
    }
}
