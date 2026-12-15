package com.armastay.honesty;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClaimValidatorTest {

    private static final String RU = "Уютная квартира на тихой улице.  Быстрый   Wi-Fi и вид на Арарат. До Каскада — 10 минут пешком.";
    private static final String HY = "Տունը գտնվում է հանգիստ փողոցում, կա անվճար կայանատեղի։";

    private final ClaimValidator validator = new ClaimValidator(10);

    private static ClaimValidator.RawClaim raw(String aspect, String claim, String quote) {
        return new ClaimValidator.RawClaim(aspect, claim, quote);
    }

    @Test
    void keepsClaimsWhoseQuoteIsInTheDescriptionAfterNormalisation() {
        ClaimValidator.Result result = validator.validate(List.of(
                raw("NOISE", "тихая улица", "на тихой улице"),
                raw("WIFI", "быстрый Wi-Fi", "быстрый wi-fi"),
                raw("LOCATION", "10 минут до Каскада", "До Каскада - 10 минут пешком")), RU);

        assertEquals(3, result.claims().size(), "case, spaces and dashes are normalised: " + result.dropped());
        assertEquals(HonestyAspect.LOCATION, result.claims().get(2).aspect());
        assertEquals(0, result.droppedTotal());
    }

    @Test
    void dropsInventedQuotesUnknownAspectsAndEmptyItemsAndCountsThem() {
        ClaimValidator.Result result = validator.validate(List.of(
                raw("VIEW", "вид на море", "вид на море"),
                raw("POOL", "бассейн", "Уютная квартира"),
                raw("NOISE", "", "на тихой улице"),
                raw("NOISE", "тихо", null)), RU);

        assertTrue(result.claims().isEmpty());
        assertEquals(1, result.dropped().get(ClaimValidator.QUOTE_NOT_IN_TEXT));
        assertEquals(1, result.dropped().get(ClaimValidator.UNKNOWN_ASPECT));
        assertEquals(2, result.dropped().get(ClaimValidator.EMPTY));
    }

    @Test
    void armenianQuotesWorkAndOneClaimPerAspectIsKept() {
        ClaimValidator.Result result = validator.validate(List.of(
                raw("NOISE", "հանգիստ փողոց", "հանգիստ փողոցում"),
                raw("PARKING", "անվճար կայանատեղի", "անվճար կայանատեղի"),
                raw("NOISE", "լուռ", "Տունը գտնվում է")), HY);

        assertEquals(List.of(HonestyAspect.NOISE, HonestyAspect.PARKING),
                result.claims().stream().map(ClaimValidator.ValidClaim::aspect).toList());
        assertEquals("հանգիստ փողոց", result.claims().get(0).claim(), "the first claim of an aspect wins");
        assertEquals(1, result.merged(), "a second claim of the same aspect is merged into the first");
        assertTrue(result.dropped().isEmpty(), "a merged duplicate is not a validator drop");
    }

    @Test
    void neverMoreThanTheConfiguredNumberOfClaims() {
        String description = "a b c d e f g h i j k l m n";
        List<ClaimValidator.RawClaim> many = new ArrayList<>();
        HonestyAspect[] aspects = HonestyAspect.values();
        for (int index = 0; index < 12; index++) {
            many.add(raw(aspects[index].name(), "claim " + index, String.valueOf((char) ('a' + index))));
        }

        ClaimValidator.Result result = new ClaimValidator(10).validate(many, description);

        assertEquals(10, result.claims().size());
        assertEquals(2, result.dropped().get(ClaimValidator.OVER_LIMIT));
    }

    @Test
    void textHelpers() {
        assertTrue(HonestyText.isQuoteOf("«ТИХО»  ночью", "Здесь \"тихо\" ночью."));
        assertTrue(HonestyText.isQuoteOf("ёлка", "Елка во дворе"));
        assertFalse(HonestyText.isQuoteOf("   ", "anything"));
        assertEquals(64, HonestyText.sha256("x").length());
        assertEquals(HonestyText.sha256(" same "), HonestyText.sha256("same"));
        assertFalse(HonestyText.sha256("a").equals(HonestyText.sha256("b")));
    }
}
