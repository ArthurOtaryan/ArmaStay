package com.armastay.events;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guards against hallucinated events: the start date must be written in the source text,
 * the city must be a known Armenian place, and the event must not be over.
 */
@Component
public class EventValidator {

    public static final String NO_TITLE = "no_title";
    public static final String DATE_NOT_IN_SOURCE = "date_not_in_source";
    public static final String UNKNOWN_CITY = "unknown_city";
    public static final String PAST = "past";
    public static final String BAD_DATES = "bad_dates";

    private static final String[] MONTHS_RU = {"январ", "феврал", "март", "апрел", "ма[йя]", "июн", "июл", "август",
            "сентябр", "октябр", "ноябр", "декабр"};
    private static final String[] MONTHS_HY = {"հունվար", "փետրվար", "մարտ", "ապրիլ", "մայիս", "հունիս", "հուլիս",
            "օգոստոս", "սեպտեմբեր", "հոկտեմբեր", "նոյեմբեր", "դեկտեմբեր"};
    private static final String[] MONTHS_EN = {"jan(?:uary)?", "feb(?:ruary)?", "mar(?:ch)?", "apr(?:il)?", "may",
            "june?", "july?", "aug(?:ust)?", "sep(?:t(?:ember)?)?", "oct(?:ober)?", "nov(?:ember)?", "dec(?:ember)?"};
    private static final int EXCERPT_RADIUS = 160;

    /** Accepted event (canonical city, end date filled) with the text that proves its date, or why it was dropped. */
    public record Result(ExtractedEvent event, String city, LocalDate endsOn, String excerpt, String rejectReason) {
        public boolean accepted() {
            return rejectReason == null;
        }
    }

    private final CityAliasResolver cityAliasResolver;
    private final CityGeoCatalog cityGeoCatalog;

    public EventValidator(CityAliasResolver cityAliasResolver, CityGeoCatalog cityGeoCatalog) {
        this.cityAliasResolver = cityAliasResolver;
        this.cityGeoCatalog = cityGeoCatalog;
    }

    public Result validate(ExtractedEvent event, String sourceText, LocalDate today) {
        if (event.title() == null || event.title().isBlank()) {
            return rejected(event, NO_TITLE);
        }
        if (event.startsOn() == null) {
            return rejected(event, DATE_NOT_IN_SOURCE);
        }
        LocalDate endsOn = event.endsOn() == null ? event.startsOn() : event.endsOn();
        if (endsOn.isBefore(event.startsOn())) {
            return rejected(event, BAD_DATES);
        }
        if (endsOn.isBefore(today)) {
            return rejected(event, PAST);
        }
        Optional<String> city = canonicalCity(event.city());
        if (city.isEmpty()) {
            return rejected(event, UNKNOWN_CITY);
        }
        Optional<String> excerpt = dateExcerpt(sourceText, event.startsOn());
        if (excerpt.isEmpty()) {
            return rejected(event, DATE_NOT_IN_SOURCE);
        }
        return new Result(event, city.get(), endsOn, excerpt.get(), null);
    }

    public Optional<String> canonicalCity(String city) {
        if (city == null || city.isBlank()) {
            return Optional.empty();
        }
        return cityGeoCatalog.findProfile(cityAliasResolver.resolve(city)).map(CityGeoCatalog.CityProfile::name);
    }

    /** The source passage around the first spelling of {@code date}, or empty when the text never mentions it. */
    Optional<String> dateExcerpt(String text, LocalDate date) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (Pattern pattern : datePatterns(date)) {
            Matcher matcher = pattern.matcher(lower);
            if (matcher.find()) {
                int from = Math.max(0, matcher.start() - EXCERPT_RADIUS);
                int to = Math.min(text.length(), matcher.end() + EXCERPT_RADIUS);
                return Optional.of(text.substring(from, to).replaceAll("\\s+", " ").trim());
            }
        }
        return Optional.empty();
    }

    static List<Pattern> datePatterns(LocalDate date) {
        String day = "0?" + date.getDayOfMonth();
        String month = "0?" + date.getMonthValue();
        int index = date.getMonthValue() - 1;
        String noDigitBefore = "(?<!\\d)";
        String noDigitAfter = "(?!\\d)";
        List<Pattern> patterns = new ArrayList<>();
        // 28.11.2026, 28/11/2026, 28-11-2026, 28.11.26, 2026-11-28
        patterns.add(Pattern.compile(noDigitBefore + day + "[./-]" + month + "[./-](?:" + date.getYear() + "|"
                + String.valueOf(date.getYear()).substring(2) + ")" + noDigitAfter));
        patterns.add(Pattern.compile(date.toString()));
        // 28 ноября, 28 նոյեմբերի, 28 November, 28 Nov
        String dayFirst = noDigitBefore + day + "(?:-?(?:го|ին|th|st|nd|rd))?\\s*(?:[-–]\\s*\\d{1,2}\\s*)?";
        patterns.add(Pattern.compile(dayFirst + MONTHS_RU[index], Pattern.UNICODE_CASE));
        patterns.add(Pattern.compile(dayFirst + MONTHS_HY[index], Pattern.UNICODE_CASE));
        patterns.add(Pattern.compile(dayFirst + "(?:of\\s+)?" + MONTHS_EN[index] + "(?![a-z])"));
        // November 28, Nov 28th, նոյեմբերի 28
        patterns.add(Pattern.compile("(?<![a-z])" + MONTHS_EN[index] + "\\.?\\s+" + day + noDigitAfter));
        patterns.add(Pattern.compile(MONTHS_HY[index] + "ի\\s+" + day + noDigitAfter, Pattern.UNICODE_CASE));
        return patterns;
    }

    private static Result rejected(ExtractedEvent event, String reason) {
        return new Result(event, null, null, null, reason);
    }
}
