package com.armastay.ai.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingDescriptionLocalizerTest {
    private final ListingDescriptionLocalizer localizer =
            new ListingDescriptionLocalizer(new CityAliasResolver());

    private static final String RUSSIAN_DESCRIPTION =
            "Трёхкомнатная квартира площадью 65 м², в Севане. "
                    + "Это отдельное жильё, а не номер в отеле. В аренду за месяц входят: кухня, отопление, горячая вода и Wi-Fi. "
                    + "Не входят: парковка, завтрак и уборка.";

    @Test
    void translatesGeneratedDescriptionToEnglish() {
        String result = localizer.localize(RUSSIAN_DESCRIPTION, QueryLanguage.EN, "Sevan");

        assertTrue(result.contains("Three-bedroom apartment"));
        assertTrue(result.contains("in Sevan"));
        assertTrue(result.contains("kitchen"));
        assertTrue(result.contains("heating"));
        assertTrue(result.contains("hot water"));
        assertTrue(result.contains("parking"));
        assertFalse(result.contains("Не входят"));
    }

    @Test
    void translatesGeneratedDescriptionToArmenian() {
        String result = localizer.localize(RUSSIAN_DESCRIPTION, QueryLanguage.HY, "Sevan");

        assertTrue(result.contains("Երեք սենյականոց բնակարան"));
        assertTrue(result.contains("Սևան"));
        assertTrue(result.contains("խոհանոց"));
        assertTrue(result.contains("ջեռուցում"));
        assertTrue(result.contains("տաք ջուր"));
        assertFalse(result.contains("Не входят"));
    }
}
