package com.armastay.favorites;

import com.armastay.entity.ListingHonestyAspect;
import com.armastay.favorites.FavoriteChanges.Changes;
import com.armastay.favorites.FavoriteChanges.HonestyChange;
import com.armastay.favorites.FavoriteChanges.Kind;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** FAV-3: which changes are news, and their wording. */
class FavoriteChangesTest {

    private static ListingHonestyAspect row(HonestyAspect aspect, ClaimStatus status, int supporting, int contradicting, boolean flag) {
        return new ListingHonestyAspect(1L, aspect, status, supporting, contradicting, flag);
    }

    @ParameterizedTest
    @CsvSource({"60.00,45.00,15.00", "60.00,59.99,0.01", "60.10,45.05,15.05"})
    void aLowerPriceIsADropInCents(BigDecimal before, BigDecimal now, BigDecimal drop) {
        assertEquals(drop, FavoriteChanges.between(before, Map.of(), now, List.of()).priceDrop());
    }

    @Test
    void aHigherEqualOrUnknownPriceIsNoNews() {
        for (BigDecimal[] pair : new BigDecimal[][]{{new BigDecimal("60"), new BigDecimal("75")},
                {new BigDecimal("60"), new BigDecimal("60.00")}, {null, BigDecimal.TEN}, {BigDecimal.TEN, null}}) {
            assertNull(FavoriteChanges.between(pair[0], Map.of(), pair[1], List.of()).priceDrop());
        }
    }

    @Test
    void newFlagsAndConfirmationsAreNewsFlagsFirst() {
        Changes changes = FavoriteChanges.between(null, Map.of("NOISE", "CONFIRMED", "WIFI", "NO_DATA"), null, List.of(
                row(HonestyAspect.WIFI, ClaimStatus.CONFIRMED, 3, 0, false),
                row(HonestyAspect.NOISE, ClaimStatus.CONTRADICTED, 1, 3, true)));
        assertEquals(List.of(new HonestyChange(Kind.FLAG, HonestyAspect.NOISE, 3, 4),
                new HonestyChange(Kind.CONFIRMED, HonestyAspect.WIFI, 3, 3)), changes.honesty());
    }

    @Test
    void whatTheGuestAlreadySawOrCannotSeeIsNoNews() {
        assertTrue(FavoriteChanges.between(null, Map.of("NOISE", "FLAG", "WIFI", "CONFIRMED"), null, List.of(
                row(HonestyAspect.NOISE, ClaimStatus.CONTRADICTED, 0, 3, true),
                row(HonestyAspect.WIFI, ClaimStatus.CONFIRMED, 4, 0, false),
                row(HonestyAspect.VIEW, ClaimStatus.DISPUTED, 2, 1, false),
                // dismissed by an admin: guests do not see it
                row(HonestyAspect.PARKING, ClaimStatus.CONTRADICTED, 0, 3, false))).honesty().isEmpty());
        assertEquals(Changes.NONE, FavoriteChanges.between(null, null, null, List.of()));
    }

    @Test
    void aFlagThatTurnedIntoAConfirmationIsNews() {
        assertEquals(Kind.CONFIRMED, FavoriteChanges.between(null, Map.of("NOISE", "FLAG"), null,
                List.of(row(HonestyAspect.NOISE, ClaimStatus.CONFIRMED, 3, 0, false))).honesty().get(0).kind());
    }

    @Test
    void theSnapshotKeepsWhatGuestsSee() {
        assertEquals(Map.of("NOISE", "FLAG", "WIFI", "CONFIRMED", "PARKING", "CONTRADICTED"), FavoriteChanges.snapshot(List.of(
                row(HonestyAspect.NOISE, ClaimStatus.CONTRADICTED, 0, 3, true),
                row(HonestyAspect.WIFI, ClaimStatus.CONFIRMED, 3, 0, false),
                row(HonestyAspect.PARKING, ClaimStatus.CONTRADICTED, 0, 3, false))));
    }

    @Test
    void theWordingOfTheTask() {
        assertEquals("Появился флаг: гости пишут, что шумно",
                FavoriteTexts.change(new HonestyChange(Kind.FLAG, HonestyAspect.NOISE, 3, 4), "ru"));
        assertEquals("Подтверждено гостями: тишина",
                FavoriteTexts.change(new HonestyChange(Kind.CONFIRMED, HonestyAspect.NOISE, 3, 3), "ru"));
        assertEquals("New flag: guests say it is noisy",
                FavoriteTexts.change(new HonestyChange(Kind.FLAG, HonestyAspect.NOISE, 3, 4), null));
    }

    @ParameterizedTest
    @EnumSource(HonestyAspect.class)
    void everyAspectHasAWordingInEveryLanguage(HonestyAspect aspect) {
        for (Kind kind : Kind.values()) {
            for (String lang : List.of("en", "ru", "hy")) {
                String text = FavoriteTexts.change(new HonestyChange(kind, aspect, 2, 2), lang);
                assertFalse(text.isBlank() || text.endsWith(": ") || text.contains("null"), text);
            }
        }
    }
}
