package com.armastay.favorites;

import com.armastay.honesty.HonestyAspect;

import java.util.Locale;

/** Wording of the changes (FAV-3) in ru/hy/en, shared by the favorites page and the chat. Templates, never a model. */
public final class FavoriteTexts {

    private FavoriteTexts() {
    }

    /** "Появился флаг: гости пишут, что шумно" / "Подтверждено гостями: тишина". */
    public static String change(FavoriteChanges.HonestyChange change, String lang) {
        return change.kind() == FavoriteChanges.Kind.FLAG
                ? pick(lang, "New flag: ", "Появился флаг: ", "Նոր նշում՝ ") + flag(change.aspect(), lang)
                : pick(lang, "Confirmed by guests: ", "Подтверждено гостями: ", "Հաստատված է հյուրերի կողմից՝ ") + confirmed(change.aspect(), lang);
    }

    private static String flag(HonestyAspect aspect, String lang) {
        return switch (aspect) {
            case NOISE -> pick(lang, "guests say it is noisy", "гости пишут, что шумно", "հյուրերը գրում են, որ աղմկոտ է");
            case CLEANLINESS -> pick(lang, "guests say it is not clean", "гости пишут, что грязно", "հյուրերը գրում են, որ մաքուր չէ");
            case WIFI -> pick(lang, "guests complain about the Wi-Fi", "гости жалуются на Wi-Fi", "հյուրերը դժգոհում են Wi-Fi-ից");
            case LOCATION -> pick(lang, "guests say the location is not as described", "гости пишут, что расположение не как в описании",
                    "հյուրերը գրում են, որ դիրքը նկարագրածի պես չէ");
            case PARKING -> pick(lang, "guests complain about the parking", "гости жалуются на парковку", "հյուրերը դժգոհում են կայանատեղիից");
            case HEATING_COOLING -> pick(lang, "guests complain about the heating or air conditioning",
                    "гости жалуются на отопление или кондиционер", "հյուրերը դժգոհում են ջեռուցումից կամ օդորակիչից");
            default -> pick(lang, "guests disagree — ", "гости пишут иначе — ", "հյուրերն այլ բան են գրում՝ ") + aspect.label(lang);
        };
    }

    private static String confirmed(HonestyAspect aspect, String lang) {
        return switch (aspect) {
            case NOISE -> pick(lang, "it is quiet", "тишина", "լռությունը");
            case CLEANLINESS -> pick(lang, "it is clean", "чистота", "մաքրությունը");
            case WIFI -> "Wi-Fi";
            case LOCATION -> pick(lang, "the location", "расположение", "դիրքը");
            case PARKING -> pick(lang, "the parking", "парковка", "կայանատեղին");
            default -> aspect.label(lang);
        };
    }

    private static String pick(String lang, String english, String russian, String armenian) {
        return switch (lang == null ? "en" : lang.trim().toLowerCase(Locale.ROOT)) {
            case "ru" -> russian;
            case "hy" -> armenian;
            default -> english;
        };
    }
}
