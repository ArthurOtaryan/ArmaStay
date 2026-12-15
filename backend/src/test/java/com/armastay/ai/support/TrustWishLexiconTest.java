package com.armastay.ai.support;

import com.armastay.honesty.HonestyAspect;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CON-2: "quiet, no overpaying, with protection" in three languages. */
class TrustWishLexiconTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "найди тихое жильё в Ереване|NOISE",
            "квартира, чтобы была тишина|NOISE",
            "find a quiet flat in Yerevan|NOISE",
            "Գտիր հանգիստ բնակարան Երևանում|NOISE",
            "чистая квартира в Гюмри|CLEANLINESS",
            "a clean room in Dilijan|CLEANLINESS",
            "մաքուր սենյակ Գյումրիում|CLEANLINESS",
            "квартира близко к центру|LOCATION",
            "flat near the city centre|LOCATION",
            "բնակարան կենտրոնին մոտ|LOCATION",
            "дом с красивым видом|VIEW",
            "house with a view|VIEW",
            "տուն գեղեցիկ տեսարանով|VIEW",
            "проверенный Wi-Fi в Ереване|WIFI",
            "flat with fast internet|WIFI",
            "արագ ինտերնետ Երևանում|WIFI",
            "confirmed parking in Gyumri|PARKING",
            "тёплая квартира в Гюмри|HEATING_COOLING",
            "տաք բնակարան Գյումրիում|HEATING_COOLING"
    })
    void qualitiesBecomeConfirmedAspects(String text, HonestyAspect aspect) {
        assertTrue(TrustWishLexicon.match(text).aspects().contains(aspect), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "квартира в Ереване с парковкой и Wi-Fi", "a flat with parking and air conditioning", "բնակարան կայանատեղիով",
            "Найди дом в Дилижане", "дешёвый отель в Гюмри до 50", "I want to rest in Sevan", "Ուզում եմ հանգստանալ Սևանում",
            "покажи видео", "free cancellation if I cancel the trip", "бесплатная отмена, если я отменю поездку"
    })
    void plainRequestsAndAmenitiesAreNotChecks(String text) {
        assertTrue(TrustWishLexicon.match(text).isEmpty(), text + " -> " + TrustWishLexicon.match(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "чтобы не переплатить", "не хочу переплачивать", "без переплаты", "по честной цене", "at a fair price",
            "I don't want to overpay", "without overpaying", "որ չգերավճարեմ", "արդար գնով"
    })
    void fairPriceWishes(String text) {
        assertEquals(Boolean.TRUE, TrustWishLexicon.match(text).fairPrice(), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "с защитой", "если концерт отменят", "на случай отмены концерта", "with protection", "if the concert is cancelled",
            "in case: if the festival gets canceled", "պաշտպանությամբ", "եթե համերգը չեղարկվի"
    })
    void protectionWishes(String text) {
        assertEquals(Boolean.TRUE, TrustWishLexicon.match(text).protection(), text);
    }

    @Test
    void theSampleRequestsOfTheTask() {
        for (String text : List.of(
                "Еду на концерт в Ереване 28 ноября. Найди тихое жильё рядом, чтобы не переплатить и с защитой, если концерт отменят.",
                "Նոյեմբերի 28-ին Երևանում համերգի եմ գնում։ Գտիր հանգիստ բնակարան մոտակայքում, որ չգերավճարեմ, և պաշտպանությամբ, եթե համերգը չեղարկվի։",
                "I'm going to a concert in Yerevan on November 28. Find a quiet place nearby, I don't want to overpay, with protection if the concert is cancelled.")) {
            TrustWishLexicon.Wishes wishes = TrustWishLexicon.match(text);
            assertEquals(Set.of(HonestyAspect.NOISE), wishes.aspects(), text);
            assertEquals(Boolean.TRUE, wishes.fairPrice(), text);
            assertEquals(Boolean.TRUE, wishes.protection(), text);
        }
    }

    @Test
    void negationIsNotAWish() {
        TrustWishLexicon.Wishes wishes = TrustWishLexicon.match("тишина не важна, Wi-Fi тоже");
        assertTrue(wishes.aspects().isEmpty());
        assertEquals(Set.of(HonestyAspect.NOISE), wishes.negated());
        assertNull(wishes.fairPrice());
    }

    @Test
    void topicsOfARemoval() {
        assertEquals(Set.of(HonestyAspect.NOISE), TrustWishLexicon.topics("убери условие про тишину").negated());
        assertEquals(Set.of(HonestyAspect.NOISE), TrustWishLexicon.topics("remove the noise condition").negated());
        assertEquals(Set.of(HonestyAspect.WIFI), TrustWishLexicon.topics("убери условие про Wi-Fi").negated());
        assertEquals(Boolean.FALSE, TrustWishLexicon.topics("убери защиту").protection());
        assertEquals(Boolean.FALSE, TrustWishLexicon.topics("убери условие про честную цену").fairPrice());
        assertEquals(Boolean.FALSE, TrustWishLexicon.topics("հանիր պաշտպանությունը").protection());
    }

    @Test
    void aConfirmedAspectReplacesItsOnlyAmenity() {
        assertEquals(List.of("KITCHEN"), TrustWishLexicon.withoutCovered(List.of("WIFI", "KITCHEN"),
                Set.of(HonestyAspect.WIFI, HonestyAspect.KITCHEN_EQUIPMENT)));
    }
}
