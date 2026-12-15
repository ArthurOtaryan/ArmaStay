package com.armastay.ai.support;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Localizes the generated catalog descriptions. Free-form landlord text is
 * returned unchanged because translating it without a translation service
 * would be less reliable than showing the original.
 */
public final class ListingDescriptionLocalizer {
    private final CityAliasResolver cityAliasResolver;

    public ListingDescriptionLocalizer(CityAliasResolver cityAliasResolver) {
        this.cityAliasResolver = cityAliasResolver;
    }

    public String localize(String description, QueryLanguage language, String canonicalCity) {
        if (description == null || description.isBlank() || language == QueryLanguage.RU) {
            return description;
        }
        String city = cityAliasResolver.displayName(canonicalCity, language);
        String localized = description;
        localized = replace(localized, canonicalCity, city);
        localized = replace(localized, cityAliasResolver.displayName(canonicalCity, QueryLanguage.RU), city);
        localized = replace(localized, cityAliasResolver.displayName(canonicalCity, QueryLanguage.HY), city);
        localized = replace(localized, "в " + cityAliasResolver.displayName(canonicalCity, QueryLanguage.RU),
                language == QueryLanguage.EN ? "in " + city : " " + city);
        if (language == QueryLanguage.EN) {
            localized = translateEnglish(localized, city);
        } else {
            localized = translateArmenian(localized, city);
        }
        if (localized.equals(description)) {
            return (language == QueryLanguage.EN ? "[Original description] " : "[Բնօրինակ նկարագրություն] ")
                    + description;
        }
        return localized;
    }

    private String translateEnglish(String text, String city) {
        String result = text
                .replace("Это отдельное жильё, а не номер в отеле.", "This is a private accommodation, not a hotel room.")
                .replace("В аренду за месяц входят:", "The monthly rental includes:")
                .replace("Не входят:", "Not included:")
                .replace("Это номер в отеле, а не квартира целиком.", "This is a hotel room, not an entire apartment.")
                .replace("В стоимость за ночь входят:", "The nightly price includes:")
                .replace("Номер категории «", "A ")
                .replace("» в гостинице ", " room at ")
                .replace(", в ", ", in ")
                .replace(". ", ". ");
        result = replaceAmenities(result, EN_AMENITIES);
        result = result.replace("Однокомнатная квартира", "One-bedroom apartment")
                .replace("Двухкомнатная квартира", "Two-bedroom apartment")
                .replace("Трёхкомнатная квартира", "Three-bedroom apartment")
                .replace("Четырёхкомнатная квартира", "Four-bedroom apartment")
                .replace("Стандарт", "Standard")
                .replace("Делюкс", "Deluxe")
                .replace("Люкс", "Suite")
                .replace(" проживания в номере", " accommodation");
        return result;
    }

    private String translateArmenian(String text, String city) {
        String result = text
                .replace("Это отдельное жильё, а не номер в отеле.", "Սա առանձին բնակարան է, ոչ թե հյուրանոցի համար։")
                .replace("В аренду за месяц входят:", "Ամսական վարձի մեջ ներառված են՝")
                .replace("Не входят:", "Ներառված չեն՝")
                .replace("Это номер в отеле, а не квартира целиком.", "Սա հյուրանոցի համար է, ոչ թե ամբողջ բնակարան։")
                .replace("В стоимость за ночь входят:", "Գիշերակացի արժեքի մեջ ներառված են՝")
                .replace("Однокомнатная квартира", "Մեկ սենյականոց բնակարան")
                .replace("Двухкомнатная квартира", "Երկու սենյականոց բնակարան")
                .replace("Трёхкомнатная квартира", "Երեք սենյականոց բնակարան")
                .replace("Четырёхкомнатная квартира", "Չորս սենյականոց բնակարան")
                .replace("Стандарт", "Ստանդարտ")
                .replace("Делюкс", "Դելյուքս")
                .replace("Люкс", "Լյուքս");
        return replaceAmenities(result, HY_AMENITIES);
    }

    private String replaceAmenities(String text, Map<String, String> translations) {
        String result = text;
        for (Map.Entry<String, String> entry : translations.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private String replace(String text, String replacement, String value) {
        return replacement == null || replacement.isBlank() || value == null
                ? text
                : text.replace(replacement, value);
    }

    private static Map<String, String> map(String... values) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            result.put(values[i], values[i + 1]);
        }
        return result;
    }

    private static final Map<String, String> EN_AMENITIES = map(
            "кухня", "kitchen", "отопление", "heating", "горячая вода", "hot water",
            "Wi-Fi", "Wi-Fi", "парковка", "parking", "завтрак", "breakfast",
            "ежедневная уборка", "daily cleaning", "трансфер из аэропорта", "airport transfer",
            "постельное бельё", "bed linen", "стиральная машина", "washing machine",
            "питание", "meals", "замена полотенец", "towel replacement", "поздний выезд", "late checkout",
            "телевизор", "TV", "кондиционер", "air conditioning", "балкон", "balcony",
            "посуда", "dishes", "уборка", "cleaning", "мини-бар", "minibar",
            "трансфер", "transfer", "сейф в номере", "in-room safe", "вторая уборка за день", "second daily cleaning",
            "спа", "spa", "проживание в номере", "room accommodation");

    private static final Map<String, String> HY_AMENITIES = map(
            "кухня", "խոհանոց", "отопление", "ջեռուցում", "горячая вода", "տաք ջուր",
            "Wi-Fi", "Wi-Fi", "парковка", "կայանատեղի", "завтрак", "նախաճաշ",
            "ежедневная уборка", "ամենօրյա մաքրում", "трансфер из аэропорта", "օդանավակայանի տրանսֆեր",
            "постельное бельё", "անկողնային սպիտակեղեն", "стиральная машина", "լվացքի մեքենա",
            "питание", "սնունդ", "замена полотенец", "սրբիչների փոխարինում", "поздний выезд", "ուշ դուրսգրում",
            "телевизор", "հեռուստացույց", "кондиционер", "օդորակիչ", "балкон", "պատշգամբ",
            "посуда", "սպասք", "уборка", "մաքրում", "мини-бар", "մինի-բար",
            "трансфер", "տրանսֆեր", "сейф в номере", "սենյակի չհրկիզվող պահարան",
            "вторая уборка за день", "օրվա երկրորդ մաքրում", "спа", "սպա",
            "проживание в номере", "համարակալում");
}
