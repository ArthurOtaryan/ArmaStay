package com.armastay.ai.support;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves common natural-language stay ranges (day+month, optional year) to ISO dates
 * so small LLMs do not ask again for dates the user already gave.
 */
@Component
public class StayDateRangeResolver {

    private static final Map<String, Month> MONTHS = Map.ofEntries(
            Map.entry("january", Month.JANUARY), Map.entry("jan", Month.JANUARY),
            Map.entry("января", Month.JANUARY), Map.entry("январь", Month.JANUARY),
            Map.entry("february", Month.FEBRUARY), Map.entry("feb", Month.FEBRUARY),
            Map.entry("февраля", Month.FEBRUARY), Map.entry("февраль", Month.FEBRUARY),
            Map.entry("march", Month.MARCH), Map.entry("mar", Month.MARCH),
            Map.entry("марта", Month.MARCH), Map.entry("март", Month.MARCH),
            Map.entry("april", Month.APRIL), Map.entry("apr", Month.APRIL),
            Map.entry("апреля", Month.APRIL), Map.entry("апрель", Month.APRIL),
            Map.entry("may", Month.MAY), Map.entry("мая", Month.MAY), Map.entry("май", Month.MAY),
            Map.entry("june", Month.JUNE), Map.entry("jun", Month.JUNE),
            Map.entry("июня", Month.JUNE), Map.entry("июнь", Month.JUNE),
            Map.entry("july", Month.JULY), Map.entry("jul", Month.JULY),
            Map.entry("июля", Month.JULY), Map.entry("июль", Month.JULY),
            Map.entry("august", Month.AUGUST), Map.entry("aug", Month.AUGUST),
            Map.entry("августа", Month.AUGUST), Map.entry("август", Month.AUGUST),
            Map.entry("september", Month.SEPTEMBER), Map.entry("sep", Month.SEPTEMBER),
            Map.entry("sept", Month.SEPTEMBER),
            Map.entry("сентября", Month.SEPTEMBER), Map.entry("сентябрь", Month.SEPTEMBER),
            Map.entry("october", Month.OCTOBER), Map.entry("oct", Month.OCTOBER),
            Map.entry("октября", Month.OCTOBER), Map.entry("октябрь", Month.OCTOBER),
            Map.entry("november", Month.NOVEMBER), Map.entry("nov", Month.NOVEMBER),
            Map.entry("ноября", Month.NOVEMBER), Map.entry("ноябрь", Month.NOVEMBER),
            Map.entry("december", Month.DECEMBER), Map.entry("dec", Month.DECEMBER),
            Map.entry("декабря", Month.DECEMBER), Map.entry("декабрь", Month.DECEMBER)
    );

    /** Month Day [-to-] Month? Day, e.g. november 15-november30, November 15 to 30 */
    private static final Pattern EN_MONTH_DAY_RANGE = Pattern.compile(
            "(?i)\\b(" + monthAlternation() + ")\\s*(\\d{1,2})"
                    + "(?:\\s*[-–—]\\s*|\\s+to\\s+|\\s+)"
                    + "(?:(" + monthAlternation() + ")\\s*)?"
                    + "(\\d{1,2})\\b"
                    + "(?:\\s*,?\\s*(\\d{4}))?"
    );

    /** Day [-to-] Day Month, e.g. 15-30 november, 10–15 October */
    private static final Pattern EN_DAY_DAY_MONTH = Pattern.compile(
            "(?i)\\b(\\d{1,2})\\s*(?:[-–—]|to)\\s*(\\d{1,2})\\s+(" + monthAlternation() + ")\\b"
                    + "(?:\\s*,?\\s*(\\d{4}))?"
    );

    /** с 15 по 30 ноября / с 15 ноября по 30 ноября */
    private static final Pattern RU_RANGE = Pattern.compile(
            "(?iuU)\\bс\\s+(\\d{1,2})(?:\\s+(" + monthAlternation() + "))?\\s+по\\s+(\\d{1,2})\\s+("
                    + monthAlternation() + ")\\b"
                    + "(?:\\s+(\\d{4}))?"
    );

    private static final Map<String, Month> HY_MONTHS = Map.ofEntries(
            Map.entry("հունվար", Month.JANUARY), Map.entry("փետրվար", Month.FEBRUARY), Map.entry("մարտ", Month.MARCH),
            Map.entry("ապրիլ", Month.APRIL), Map.entry("մայիս", Month.MAY), Map.entry("հունիս", Month.JUNE),
            Map.entry("հուլիս", Month.JULY), Map.entry("օգոստոս", Month.AUGUST), Map.entry("սեպտեմբեր", Month.SEPTEMBER),
            Map.entry("հոկտեմբեր", Month.OCTOBER), Map.entry("նոյեմբեր", Month.NOVEMBER), Map.entry("դեկտեմբեր", Month.DECEMBER));
    private static final String HY_MONTH = "(" + String.join("|", HY_MONTHS.keySet()) + ")(?:ի|ին)?(?!\\p{L})";
    private static final int UNICODE = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    /** 10–12 мая (also English months; Cyrillic-safe edges) */
    private static final Pattern DAY_DAY_MONTH = Pattern.compile("(?<![\\p{L}\\d.])(\\d{1,2})\\s*(?:[-–—]|до|по)\\s*(\\d{1,2})\\s+("
            + monthAlternation() + ")(?!\\p{L})(?:\\s+(\\d{4})(?!\\d))?", UNICODE);
    /** մայիսի 10-12, մայիսի 10-ից 12, մայիսի 10-ից մինչև 12 */
    private static final Pattern HY_MONTH_DAYS = Pattern.compile("(?<!\\p{L})" + HY_MONTH
            + "\\s+(\\d{1,2})\\s*(?:[-–—]\\s*ից\\s*(?:մինչև\\s+)?|ից\\s*(?:մինչև\\s+)?|[-–—]\\s*)(\\d{1,2})(?!\\d)", UNICODE);
    /** 10-12 մայիսի, 15-ից 17 դեկտեմբեր */
    private static final Pattern HY_DAYS_MONTH = Pattern.compile("(?<!\\d)(\\d{1,2})\\s*(?:[-–—]\\s*ից\\s*(?:մինչև\\s+)?|ից\\s*(?:մինչև\\s+)?|[-–—]\\s*)(\\d{1,2})\\s+"
            + HY_MONTH, UNICODE);
    private static final Pattern ONE_DAY_MONTH = Pattern.compile("(?<![\\p{L}\\d.])(\\d{1,2})(?:st|nd|rd|th|-?го)?\\s+(?:of\\s+)?("
            + monthAlternation() + ")(?!\\p{L})", UNICODE);
    private static final Pattern ONE_MONTH_DAY = Pattern.compile("(?<!\\p{L})(" + monthAlternation() + ")\\s+(\\d{1,2})(?!\\d)", UNICODE);
    private static final Pattern HY_ONE_MONTH_DAY = Pattern.compile("(?<!\\p{L})" + HY_MONTH + "\\s+(\\d{1,2})(?!\\d)", UNICODE);

    private static final Pattern NIGHTS = Pattern.compile("(?<!\\d)(\\d{1,2})[\\s-]*(?:ноч\\p{L}*|nights?|գիշեր\\p{L}*)", UNICODE);
    private static final Pattern WEEKEND = Pattern.compile(
            "на\\s+(?:эти\\s+|ближайшие\\s+)?выходны|(?:this|the|for)\\s+weekend|շաբաթավերջ", UNICODE);

    private final Clock clock;

    public StayDateRangeResolver(Clock clock) {
        this.clock = clock;
    }

    /** A range, "с 10 декабря на 2 ночи", or the weekend (the next Saturday to Monday). */
    public Optional<ResolvedStay> resolve(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        Optional<ResolvedStay> range = resolveRange(text);
        if (range.isPresent()) {
            return range;
        }
        Optional<LocalDate> day = singleDate(text);
        if (day.isPresent()) {
            Matcher nights = NIGHTS.matcher(text);
            if (nights.find()) {
                int count = Integer.parseInt(nights.group(1));
                return count >= 1 && count <= 60
                        ? Optional.of(new ResolvedStay(day.get(), day.get().plusDays(count))) : Optional.empty();
            }
            return Optional.empty();
        }
        if (WEEKEND.matcher(text).find()) {
            LocalDate saturday = LocalDate.now(clock).with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SATURDAY));
            return Optional.of(new ResolvedStay(saturday, saturday.plusDays(2)));
        }
        return Optional.empty();
    }

    private Optional<ResolvedStay> resolveRange(String text) {
        LocalDate today = LocalDate.now(clock);

        Matcher ru = RU_RANGE.matcher(text);
        if (ru.find()) {
            int dayIn = Integer.parseInt(ru.group(1));
            Month monthIn = ru.group(2) != null ? month(ru.group(2)) : month(ru.group(4));
            int dayOut = Integer.parseInt(ru.group(3));
            Month monthOut = month(ru.group(4));
            Integer year = ru.group(5) != null ? Integer.parseInt(ru.group(5)) : null;
            return Optional.of(resolveYear(today, monthIn, dayIn, monthOut, dayOut, year));
        }

        Matcher enMonthFirst = EN_MONTH_DAY_RANGE.matcher(text);
        if (enMonthFirst.find()) {
            Month monthIn = month(enMonthFirst.group(1));
            int dayIn = Integer.parseInt(enMonthFirst.group(2));
            Month monthOut = enMonthFirst.group(3) != null ? month(enMonthFirst.group(3)) : monthIn;
            int dayOut = Integer.parseInt(enMonthFirst.group(4));
            Integer year = enMonthFirst.group(5) != null ? Integer.parseInt(enMonthFirst.group(5)) : null;
            return Optional.of(resolveYear(today, monthIn, dayIn, monthOut, dayOut, year));
        }

        Matcher enDayFirst = EN_DAY_DAY_MONTH.matcher(text);
        if (enDayFirst.find()) {
            int dayIn = Integer.parseInt(enDayFirst.group(1));
            int dayOut = Integer.parseInt(enDayFirst.group(2));
            Month month = month(enDayFirst.group(3));
            Integer year = enDayFirst.group(4) != null ? Integer.parseInt(enDayFirst.group(4)) : null;
            return Optional.of(resolveYear(today, month, dayIn, month, dayOut, year));
        }

        // Cyrillic needs its own edges (\\b is ASCII-only since Java 19): "10–12 мая", "на 10-12 мая".
        Matcher cyrillic = DAY_DAY_MONTH.matcher(text);
        if (cyrillic.find()) {
            Month month = month(cyrillic.group(3));
            return range(today, month, cyrillic.group(1), cyrillic.group(2), cyrillic.group(4));
        }
        Matcher armenian = HY_MONTH_DAYS.matcher(text);
        if (armenian.find()) {
            return range(today, HY_MONTHS.get(armenian.group(1).toLowerCase(Locale.ROOT)), armenian.group(2), armenian.group(3), null);
        }
        Matcher armenianDays = HY_DAYS_MONTH.matcher(text);
        if (armenianDays.find()) {
            return range(today, HY_MONTHS.get(armenianDays.group(3).toLowerCase(Locale.ROOT)), armenianDays.group(1), armenianDays.group(2), null);
        }
        return Optional.empty();
    }

    private Optional<ResolvedStay> range(LocalDate today, Month month, String dayIn, String dayOut, String year) {
        int from = Integer.parseInt(dayIn);
        int to = Integer.parseInt(dayOut);
        if (from < 1 || to > 31 || to <= from) {
            return Optional.empty();
        }
        return Optional.of(resolveYear(today, month, from, month, to, year == null ? null : Integer.valueOf(year)));
    }

    /**
     * One day ("28 ноября", "November 28", "Նոյեմբերի 28-ին"): the next such date from today. Only when the text names
     * exactly one; a range is {@link #resolve}'s job. Used to find an event by its day, never to invent a stay.
     */
    public Optional<LocalDate> singleDate(String text) {
        if (text == null || text.isBlank() || resolveRange(text).isPresent()) {
            return Optional.empty();
        }
        LocalDate today = LocalDate.now(clock);
        java.util.Set<LocalDate> dates = new java.util.LinkedHashSet<>();
        Matcher dayMonth = ONE_DAY_MONTH.matcher(text);
        while (dayMonth.find()) {
            next(today, month(dayMonth.group(2)), dayMonth.group(1)).ifPresent(dates::add);
        }
        Matcher monthDay = ONE_MONTH_DAY.matcher(text);
        while (monthDay.find()) {
            next(today, month(monthDay.group(1)), monthDay.group(2)).ifPresent(dates::add);
        }
        Matcher armenian = HY_ONE_MONTH_DAY.matcher(text);
        while (armenian.find()) {
            next(today, HY_MONTHS.get(armenian.group(1).toLowerCase(Locale.ROOT)), armenian.group(2)).ifPresent(dates::add);
        }
        return dates.size() == 1 ? Optional.of(dates.iterator().next()) : Optional.empty();
    }

    private static Optional<LocalDate> next(LocalDate today, Month month, String rawDay) {
        int day = Integer.parseInt(rawDay);
        if (month == null || day < 1 || day > month.maxLength()) {
            return Optional.empty();
        }
        LocalDate date = safeDate(today.getYear(), month, day);
        return Optional.of(date.isBefore(today) ? safeDate(today.getYear() + 1, month, day) : date);
    }

    public Optional<String> hintFor(String userText) {
        return resolve(userText).map(stay ->
                "[Resolved stay dates for tools: checkInDate=" + stay.checkIn()
                        + ", checkOutDate=" + stay.checkOut()
                        + ". Use these ISO dates with search_available_rooms; do not ask for dates again.]"
        );
    }

    private ResolvedStay resolveYear(
            LocalDate today,
            Month monthIn,
            int dayIn,
            Month monthOut,
            int dayOut,
            Integer explicitYear
    ) {
        int year = explicitYear != null ? explicitYear : today.getYear();
        LocalDate checkIn = safeDate(year, monthIn, dayIn);
        LocalDate checkOut = safeDate(year, monthOut, dayOut);
        if (checkOut.isBefore(checkIn) || checkOut.isEqual(checkIn)) {
            checkOut = safeDate(year + 1, monthOut, dayOut);
        }
        if (explicitYear == null && !checkOut.isAfter(today)) {
            year = today.getYear() + 1;
            checkIn = safeDate(year, monthIn, dayIn);
            checkOut = safeDate(year, monthOut, dayOut);
            if (checkOut.isBefore(checkIn) || checkOut.isEqual(checkIn)) {
                checkOut = safeDate(year + 1, monthOut, dayOut);
            }
        }
        return new ResolvedStay(checkIn, checkOut);
    }

    private static LocalDate safeDate(int year, Month month, int day) {
        int maxDay = month.length(java.time.Year.isLeap(year));
        int clamped = Math.min(Math.max(day, 1), maxDay);
        return LocalDate.of(year, month, clamped);
    }

    private static Month month(String raw) {
        return MONTHS.get(raw.toLowerCase(Locale.ROOT));
    }

    private static String monthAlternation() {
        return MONTHS.keySet().stream()
                .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                .reduce((a, b) -> a + "|" + b)
                .orElseThrow();
    }

    public record ResolvedStay(LocalDate checkIn, LocalDate checkOut) {
    }
}
