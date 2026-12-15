package com.armastay.ai.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CityAliasResolverTest {

    private final CityAliasResolver resolver = new CityAliasResolver();

    @Test
    void resolve_mapsRussianYerevan() {
        assertEquals("Yerevan", resolver.resolve("Ереван"));
        assertEquals("Yerevan", resolver.resolve("ереван"));
    }

    @Test
    void resolve_mapsArmenianSevanAndYerevan() {
        assertEquals("Yerevan", resolver.resolve("Երևան"));
        assertEquals("Sevan", resolver.resolve("Սևան"));
        assertEquals("Dilijan", resolver.resolve("Դիլիջան"));
        assertEquals("Tsaghkadzor", resolver.resolve("Ծաղկաձոր"));
    }

    @Test
    void findCanonicalInText_readsInflectedSevan() {
        assertEquals("Sevan", resolver.findCanonicalInText("двушка в севане").orElseThrow());
        assertEquals("Sevan", resolver.findCanonicalInText("երկսենյականոց Սևանում").orElseThrow());
    }

    @Test
    void findAll_keepsBothCitiesInOrder() {
        assertEquals(java.util.List.of("Yerevan", "Gyumri"), resolver.findAllCanonicalInText("в Ереване либо в Гюмри"));
    }

    @Test
    void displayName_usesReplyLanguage() {
        assertEquals("Севан", resolver.displayName("Sevan", QueryLanguage.RU));
        assertEquals("Սևան", resolver.displayName("Sevan", QueryLanguage.HY));
        assertEquals("Sevan", resolver.displayName("Sevan", QueryLanguage.EN));
    }

    @Test
    void resolve_keepsUnknownCityForLaterValidation() {
        assertEquals("Sevastopol", resolver.resolve("Sevastopol"));
    }

    @Test
    void smallerTownsLikeVediAreKnownInThreeLanguages() {
        assertEquals("Vedi", resolver.findCanonicalInText("а рядом с Веди?").orElseThrow());
        assertEquals("Vedi", resolver.resolve("Վեդի"));
        assertEquals("Vagharshapat", resolver.findCanonicalInText("дом в Эчмиадзине").orElseThrow());
        assertEquals("Ехегнадзор", resolver.displayName("Yeghegnadzor", QueryLanguage.RU));
    }

    @Test
    void ordinaryWordsDoNotTurnIntoTowns() {
        assertTrue(resolver.findAllCanonicalInText("введи даты заезда").isEmpty());
        assertTrue(resolver.findAllCanonicalInText("սպիտակ տուն").isEmpty(), "Armenian for 'white house'");
    }

    @Test
    void villagesFromGeoNamesAreReadInLocationPhrases() {
        assertEquals("Marmashen", resolver.findCanonicalInText("а рядом с Мармашеном?").orElseThrow());
        assertEquals("Marmashen", resolver.findCanonicalInText("Մարմաշենի մոտ տուն").orElseThrow());
        assertEquals("Odzun", resolver.findCanonicalInText("дом в Одзуне").orElseThrow());
        assertEquals("Odzun", resolver.resolve("Օձուն"));
        assertEquals("Мармашен", resolver.displayName("Marmashen", QueryLanguage.RU));
        assertTrue(resolver.findAllCanonicalInText("в субботу в центре недорого").isEmpty());
        assertEquals("Sevan", resolver.findCanonicalInText("в Севане").orElseThrow(), "hand-made list wins");
    }

    @Test
    void hostListingInAVillageIsSavedUnderTheEnglishName() {
        assertEquals("Marmashen", com.armastay.utils.ListingNumbers.canonicalCity("Мармашен"));
        assertEquals("Vedi", com.armastay.utils.ListingNumbers.canonicalCity("Վեդի"));
        assertEquals("Nowhereville", com.armastay.utils.ListingNumbers.canonicalCity("Nowhereville"));
    }

    @Test
    void districtsAndCountryPhrases() {
        assertEquals("Shengavit", resolver.findCanonicalInText("хочу в районе Шенгавит").orElseThrow());
        assertEquals("Shengavit", resolver.findCanonicalInText("в области Шенгавит").orElseThrow());
        assertEquals("Shengavit", resolver.findCanonicalInText("в Шенгавите").orElseThrow());
        assertTrue(resolver.findAllCanonicalInText("Հայաստանում տուն").isEmpty(), "'in Armenia' is the whole country");
        assertTrue(resolver.findAllCanonicalInText("дом в Армении").isEmpty());
    }
}
