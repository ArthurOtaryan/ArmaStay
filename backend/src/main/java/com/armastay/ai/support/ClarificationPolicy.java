package com.armastay.ai.support;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Decides, without the model, whether a search has to wait for one answer (CON-4): no place and no event, or dates
 * named in words that do not give a check-in and a check-out. One question at a time, the place first; a request that
 * can be searched as it is gets no question.
 */
public final class ClarificationPolicy {

    public enum Question { LOCATION, DATES }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String B = "(?<!\\p{L})";
    private static final String E = "(?!\\p{L})";

    private static final Pattern SEARCH_VERB = Pattern.compile(
            B + "(?:найд|найти|ищу|ищем|подбер|поищи|нуж(?:ен|на|но|ны)|хочу|хотим|снять|сниму)"
                    + "|" + B + "(?:find|looking\\s+for|look\\s+for|search\\s+for|need|want|rent)" + E
                    + "|գտիր|գտնել|գտեք|փնտր|ուզում|պետք\\s+է", FLAGS);
    private static final Pattern HOUSING = Pattern.compile(
            B + "(?:жиль|квартир|домик|дом(?:а|ик)?" + E + "|коттедж|отел|гостиниц|номер|студи|апартамент)"
                    + "|" + B + "(?:apartment|flat|house|cottage|villa|hotel|room|studio|place\\s+to\\s+stay|stay|accommodation)s?" + E
                    + "|տուն|տնակ|բնակարան|հյուրանոց|սենյակ|կացարան", FLAGS);
    /** Questions about a booking or one listing are not a search. */
    private static final Pattern NOT_A_SEARCH = Pattern.compile(
            "отмен\\p{L}*\\s+(?:брон|номер)|мо(?:я|ю|и|ей|их)\\s+брон|возврат|избранн|"
                    + "cancel\\s+(?:my|the)\\s+booking|my\\s+bookings?|refund|favou?rites|"
                    + "իմ\\s+ամրագր|նախընտր", FLAGS);
    /** "у озера", "на лыжи": a kind of place the catalog resolves without a town. */
    private static final Pattern KIND_OF_PLACE = Pattern.compile(
            "озер|лыж|спа-?" + E + "|санатор|монастыр|винодел|" + B + "(?:lake|ski|spa|monaster|winer)"
                    + "|լիճ|լճ|դահուկ|վանք|գինեգործ", FLAGS);
    private static final Pattern ANYWHERE = Pattern.compile(
            "где\\s+угодно|без\\s+разницы|вс[её]\\s+равно|" + B + "везде" + E + "|(?:в\\s+)?любо[йм]\\p{L}*\\s*(?:город|мест)?\\p{L}*|не\\s*важно"
                    + "|по\\s+всей\\s+стране|anywhere|any\\s+(?:town|city|place)|doesn't\\s+matter|don't\\s+care|whole\\s+country"
                    + "|ցանկացած|միևնույն\\s+է|կարևոր\\s+չէ|ամենուր", FLAGS);
    private static final Pattern NO_DATES = Pattern.compile(
            "без\\s+дат|пока\\s+не\\s+знаю|не\\s+знаю|не\\s*важно|любые|вс[её]\\s+равно"
                    + "|any\\s+dates?|no\\s+dates?|don't\\s+know|not\\s+sure|doesn't\\s+matter|flexible"
                    + "|չգիտեմ|ցանկացած|առանց\\s+ամսաթվ|կարևոր\\s+չէ", FLAGS);

    private static final String RU_MONTH_IN = "январе|феврале|марте|апреле|мае|июне|июле|августе|сентябре|октябре|ноябре|декабре";
    private static final String EN_MONTH = "january|february|march|april|may|june|july|august|september|october|november|december";
    private static final String HY_MONTH = "հունվար|փետրվար|մարտ|ապրիլ|մայիս|հունիս|հուլիս|օգոստոս|սեպտեմբեր|հոկտեմբեր|նոյեմբեր|դեկտեմբեր";
    private static final Pattern VAGUE_DATES = Pattern.compile(
            B + "в\\s+(?:" + RU_MONTH_IN + ")" + E + "|на\\s+(?:следующ|этой|будущ)\\p{L}*\\s+недел|в\\s+следующем\\s+месяце"
                    + "|" + B + "(?:in|during|this|next)\\s+(?:" + EN_MONTH + ")" + E + "(?!\\s+\\d)|next\\s+(?:week|month)"
                    + "|" + B + "(?:" + HY_MONTH + ")ին" + E + "(?!\\s+\\d)|(?:հաջորդ|մյուս)\\s+(?:շաբաթ|ամիս)", FLAGS);

    private ClarificationPolicy() {
    }

    /** "Найди тихую квартиру", "I need a flat": a request to search (needs a search word and a kind of stay). */
    public static boolean startsSearch(String text) {
        return text != null && SEARCH_VERB.matcher(text).find() && HOUSING.matcher(text).find()
                && !NOT_A_SEARCH.matcher(text).find();
    }

    /** The guest named something that is not a town but can be searched, or said the place does not matter. */
    public static boolean needsNoTown(String text) {
        return text != null && (KIND_OF_PLACE.matcher(text).find() || ANYWHERE.matcher(text).find());
    }

    public static boolean anywhere(String text) {
        return text != null && ANYWHERE.matcher(text).find();
    }

    public static boolean withoutDates(String text) {
        return text != null && NO_DATES.matcher(text).find();
    }

    /** Dates are meant ("в декабре", one day without a departure) but do not give a stay. */
    public static boolean vagueDates(String text, StayDateRangeResolver resolver) {
        if (text == null || resolver.resolve(text).isPresent()) {
            return false;
        }
        return VAGUE_DATES.matcher(text.toLowerCase(Locale.ROOT)).find() || resolver.singleDate(text).isPresent();
    }

    public static Optional<Question> question(boolean placeKnown, boolean datesKnown, boolean vagueDates) {
        if (!placeKnown) {
            return Optional.of(Question.LOCATION);
        }
        return !datesKnown && vagueDates ? Optional.of(Question.DATES) : Optional.empty();
    }

    public static String text(Question question, QueryLanguage language) {
        return question == Question.LOCATION
                ? switch (language) {
                    case RU -> "В каком городе или рядом с каким событием искать?";
                    case HY -> "Ո՞ր քաղաքում կամ ո՞ր միջոցառման մոտ փնտրեմ։";
                    case EN -> "Which town, or near which event, should I search?";
                }
                : switch (language) {
                    case RU -> "Уточните даты: день заезда и день выезда, например «10–12 декабря».";
                    case HY -> "Ճշտեք ամսաթվերը՝ մուտքի և մեկնման օրերը, օրինակ՝ «դեկտեմբերի 10-12»։";
                    case EN -> "Please give the dates: check-in and check-out, for example “10–12 December”.";
                };
    }
}
