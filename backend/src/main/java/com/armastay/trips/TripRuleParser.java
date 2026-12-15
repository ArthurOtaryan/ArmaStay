package com.armastay.trips;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.QueryLanguage;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a trip request with rules, in ru / en / hy — the fallback when no model answers, and the gap filler when the
 * model leaves a field empty. Conservative: a field it is not sure about stays null. "11 дней" means 10 nights
 * (the guest leaves on the last day); "10 ночей" is taken as written.
 */
@Component
public class TripRuleParser {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String B = "(?<![\\p{L}\\d])";
    private static final String E = "(?![\\p{L}])";

    private static final Map<String, Integer> NUMBER_WORDS = numberWords();
    private static final String NUMBER = "(\\d{1,2}|" + String.join("|", NUMBER_WORDS.keySet()) + ")";

    private static final Pattern NIGHTS = Pattern.compile(B + NUMBER + "[\\s-]*(?:ноч\\p{L}*|nights?|գիշեր\\p{L}*)", FLAGS);
    private static final Pattern DAYS = Pattern.compile(B + NUMBER + "[\\s-]*(?:дн(?:я|ей)|день|сут\\p{L}*|days?|օր(?:ով|վա|յա|)" + E + ")", FLAGS);
    private static final Pattern WEEKS = Pattern.compile(B + "(?:" + NUMBER + "[\\s-]*)?(?:недел\\p{L}*|weeks?|շաբաթ\\p{L}*)", FLAGS);

    private static final Map<String, Month> MONTHS = months();
    private static final String MONTH = "(" + String.join("|", MONTHS.keySet()) + ")\\p{L}*";
    private static final Pattern DAY_MONTH = Pattern.compile(B + "(\\d{1,2})(?:st|nd|rd|th|-?го|-?ին)?\\s+(?:of\\s+)?" + MONTH, FLAGS);
    private static final Pattern MONTH_DAY = Pattern.compile(B + MONTH + "\\s+(\\d{1,2})(?!\\d)", FLAGS);
    private static final Pattern ISO = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");
    private static final Pattern DOTTED = Pattern.compile(B + "(\\d{1,2})[./](\\d{1,2})(?:[./](\\d{4}))?(?!\\d)");

    private static final Pattern MONEY_AFTER = Pattern.compile(
            "(\\d{1,3}(?:[\\s,]\\d{3})+|\\d+)\\s*(?:\\$|usd|долл\\p{L}*|бакс\\p{L}*|dollars?|bucks|դոլար\\p{L}*)", FLAGS);
    private static final Pattern MONEY_BEFORE = Pattern.compile("\\$\\s*(\\d{1,3}(?:[\\s,]\\d{3})+|\\d+)", FLAGS);
    private static final Pattern HOURS = Pattern.compile(
            B + "(\\d{1,2}(?:[.,]\\d)?|" + String.join("|", NUMBER_WORDS.keySet()) + ")[\\s-]*(?:час\\p{L}*|ч\\.?" + E
                    + "|hours?|hrs?|h" + E + "|ժամ\\p{L}*)", FLAGS);

    private static final Pattern ADULTS = Pattern.compile(String.join("|",
            B + "нас\\s+" + NUMBER,
            B + NUMBER + "\\s*(?:человек\\p{L}*|чел\\.?|взросл\\p{L}*|туриста?|people|persons|adults?|guests|travell?ers|of\\s+us|հոգի|մեծահասակ\\p{L}*)",
            B + "for\\s+" + NUMBER + "(?![\\p{L}\\d])(?!\\s*(?:days?|nights?|weeks?|hours?|hrs?))"), FLAGS);
    private static final Pattern CHILDREN = Pattern.compile(
            B + NUMBER + "\\s*(?:дет\\p{L}*|ребен\\p{L}*|ребён\\p{L}*|kids?|children|child|երեխա\\p{L}*)", FLAGS);
    private static final Pattern ONE_CHILD = Pattern.compile(
            "с\\s+ребен\\p{L}*|с\\s+ребён\\p{L}*|with\\s+(?:a|our|my)\\s+(?:kid|child|baby|son|daughter)|երեխայի\\s+հետ", FLAGS);
    private static final Pattern PAIR = Pattern.compile(String.join("|",
            B + "вдво[её]м", B + "с\\s+(?:женой|мужем|девушкой|парнем|подругой|другом|супруг\\p{L}*)",
            B + "(?:a\\s+)?couple" + E, B + "(?:my|with)\\s+(?:wife|husband|partner|girlfriend|boyfriend)",
            "երկուսով", "կնոջս\\s+հետ", "ամուսնուս\\s+հետ", "ընկերոջս\\s+հետ"), FLAGS);
    private static final Pattern THREE = Pattern.compile(B + "втро[её]м|երեքով", FLAGS);
    private static final Pattern FOUR = Pattern.compile(B + "вчетвером|չորսով", FLAGS);
    private static final Pattern SOLO = Pattern.compile(
            B + "(?:я\\s+один|я\\s+одна|в\\s+одиночку|solo|alone|by\\s+myself|մենակ)" + E, FLAGS);

    private static final Pattern CALM = Pattern.compile(
            "спокойн|неспешн|не\\s+спеша|без\\s+спешки|расслаб|relax|slow|calm|easy|leisure|հանգիստ|առանց\\s+շտապելու", FLAGS);
    private static final Pattern ACTIVE = Pattern.compile(
            "активн|насыщенн|побольше\\s+мест|как\\s+можно\\s+больше|active|packed|as\\s+much\\s+as|fast[-\\s]paced|ակտիվ|շատ\\s+տեղեր", FLAGS);

    private static final Pattern START = Pattern.compile(String.join("|",
            "(?:прилета\\p{L}*|прилечу|приезжа\\p{L}*|начн\\p{L}*|начать|начинаем|старт\\p{L}*)\\s+(?:в|во|из)\\s+([\\p{L}-]+)",
            "(?:arriv\\w*|land\\w*|fly\\w*\\s+into|start\\w*|begin\\w*)\\s+(?:in|at|into|from)\\s+([\\p{L}-]+)",
            "([\\p{IsArmenian}]+)\\s+(?:ժամանում|կժամանենք|վայրէջք|սկսում|կսկսենք|սկսել)"), FLAGS);
    private static final Pattern FINISH = Pattern.compile(String.join("|",
            "(?:улета\\p{L}*|улечу|законч\\p{L}*|финиш\\p{L}*|конец)\\s+(?:в|во|из)\\s+([\\p{L}-]+)",
            "(?:fly\\w*\\s+out\\s+of|leav\\w*\\s+from|depart\\w*\\s+from|end\\w*|finish\\w*)\\s+(?:in|at|from|of)\\s+([\\p{L}-]+)",
            "([\\p{IsArmenian}]+)\\s+(?:ավարտ\\p{L}*|թռչում|մեկնում)"), FLAGS);

    private static final Map<TripInterest, Pattern> INTERESTS = interests();

    private final CityAliasResolver cityAliasResolver;
    private final CityGeoCatalog cityGeoCatalog;
    private final Clock clock;

    public TripRuleParser(CityAliasResolver cityAliasResolver, CityGeoCatalog cityGeoCatalog, Clock clock) {
        this.cityAliasResolver = cityAliasResolver;
        this.cityGeoCatalog = cityGeoCatalog;
        this.clock = clock;
    }

    public TripRequest parse(String raw) {
        String text = raw == null ? "" : raw.replace('ё', 'е').replace(' ', ' ');
        LocalDate today = LocalDate.now(clock);
        Integer adults = adults(text);
        return new TripRequest(date(text, today), nights(text), adults, children(text), interests(text), pace(text),
                hours(text), budget(text), town(START, text), town(FINISH, text), QueryLanguage.detect(raw).name());
    }

    Integer nights(String text) {
        Matcher nights = NIGHTS.matcher(text);
        if (nights.find()) {
            return number(nights.group(1));
        }
        Matcher days = DAYS.matcher(text);
        while (days.find()) {
            Integer count = number(days.group(1));
            if (count != null && count >= 2) {
                return count - 1;
            }
        }
        Matcher weeks = WEEKS.matcher(text);
        if (weeks.find()) {
            Integer count = weeks.group(1) == null ? 1 : number(weeks.group(1));
            return count == null ? null : count * 7 - 1;
        }
        return null;
    }

    LocalDate date(String text, LocalDate today) {
        Matcher iso = ISO.matcher(text);
        if (iso.find()) {
            return safe(Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)), Integer.parseInt(iso.group(3)));
        }
        Matcher dayMonth = DAY_MONTH.matcher(text);
        if (dayMonth.find()) {
            return upcoming(today, month(dayMonth.group(2)), Integer.parseInt(dayMonth.group(1)));
        }
        Matcher monthDay = MONTH_DAY.matcher(text);
        if (monthDay.find()) {
            return upcoming(today, month(monthDay.group(1)), Integer.parseInt(monthDay.group(2)));
        }
        Matcher dotted = DOTTED.matcher(text);
        if (dotted.find()) {
            int day = Integer.parseInt(dotted.group(1));
            int monthNumber = Integer.parseInt(dotted.group(2));
            if (monthNumber >= 1 && monthNumber <= 12) {
                if (dotted.group(3) != null) {
                    return safe(Integer.parseInt(dotted.group(3)), monthNumber, day);
                }
                return upcoming(today, Month.of(monthNumber), day);
            }
        }
        return null;
    }

    Integer adults(String text) {
        Matcher matcher = ADULTS.matcher(text);
        while (matcher.find()) {
            for (int group = 1; group <= matcher.groupCount(); group++) {
                if (matcher.group(group) != null) {
                    Integer value = number(matcher.group(group));
                    if (value != null && value >= 1 && value <= 16) {
                        return value;
                    }
                }
            }
        }
        if (FOUR.matcher(text).find()) {
            return 4;
        }
        if (THREE.matcher(text).find()) {
            return 3;
        }
        if (PAIR.matcher(text).find()) {
            return 2;
        }
        if (SOLO.matcher(text).find()) {
            return 1;
        }
        return null;
    }

    Integer children(String text) {
        Matcher matcher = CHILDREN.matcher(text);
        if (matcher.find()) {
            return number(matcher.group(1));
        }
        return ONE_CHILD.matcher(text).find() ? 1 : null;
    }

    Set<TripInterest> interests(String text) {
        Set<TripInterest> found = EnumSet.noneOf(TripInterest.class);
        INTERESTS.forEach((interest, pattern) -> {
            if (pattern.matcher(text).find()) {
                found.add(interest);
            }
        });
        return found;
    }

    TripRequest.Pace pace(String text) {
        if (CALM.matcher(text).find()) {
            return TripRequest.Pace.CALM;
        }
        return ACTIVE.matcher(text).find() ? TripRequest.Pace.ACTIVE : null;
    }

    Double hours(String text) {
        Matcher matcher = HOURS.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        String value = matcher.group(1).replace(',', '.');
        Integer word = NUMBER_WORDS.get(value.toLowerCase(Locale.ROOT));
        double hours = word != null ? word : Double.parseDouble(value);
        return hours >= 0.5 && hours <= 10 ? hours : null;
    }

    BigDecimal budget(String text) {
        for (Pattern pattern : List.of(MONEY_AFTER, MONEY_BEFORE)) {
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                String digits = matcher.group(1).replaceAll("[\\s,]", "");
                try {
                    BigDecimal value = new BigDecimal(digits);
                    if (value.signum() > 0) {
                        return value;
                    }
                } catch (NumberFormatException ignored) {
                    // not a number after all
                }
            }
        }
        return null;
    }

    private String town(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            for (int group = 1; group <= matcher.groupCount(); group++) {
                String word = matcher.group(group);
                if (word == null) {
                    continue;
                }
                Optional<String> town = cityAliasResolver.findCanonicalInText(word)
                        .flatMap(name -> cityGeoCatalog.findProfile(name).map(CityGeoCatalog.CityProfile::name));
                if (town.isPresent()) {
                    return town.get();
                }
            }
        }
        return null;
    }

    private static Integer number(String raw) {
        if (raw == null) {
            return null;
        }
        Integer word = NUMBER_WORDS.get(raw.toLowerCase(Locale.ROOT));
        if (word != null) {
            return word;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static Month month(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, Month> entry : MONTHS.entrySet()) {
            if (lower.matches(entry.getKey() + ".*")) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static LocalDate upcoming(LocalDate today, Month month, int day) {
        if (month == null) {
            return null;
        }
        LocalDate date = safe(today.getYear(), month.getValue(), day);
        if (date != null && date.isBefore(today)) {
            date = safe(today.getYear() + 1, month.getValue(), day);
        }
        return date;
    }

    private static LocalDate safe(int year, int month, int day) {
        try {
            return LocalDate.of(year, month, day);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static Map<String, Integer> numberWords() {
        Map<String, Integer> words = new LinkedHashMap<>();
        // Longer words first so that "двенадцать" is not read as "два".
        String[][] table = {
                {"четырнадцать", "14"}, {"двенадцать", "12"}, {"одиннадцать", "11"}, {"десять", "10"},
                {"девять", "9"}, {"восемь", "8"}, {"семь", "7"}, {"шесть", "6"}, {"пять", "5"}, {"четыре", "4"},
                {"четверо", "4"}, {"пятеро", "5"}, {"шестеро", "6"}, {"трое", "3"}, {"двое", "2"},
                {"три", "3"}, {"две", "2"}, {"два", "2"},
                {"fourteen", "14"}, {"twelve", "12"}, {"eleven", "11"}, {"ten", "10"}, {"nine", "9"}, {"eight", "8"},
                {"seven", "7"}, {"six", "6"}, {"five", "5"}, {"four", "4"}, {"three", "3"}, {"two", "2"},
                {"տասնչորս", "14"}, {"տասներկու", "12"}, {"տասնմեկ", "11"}, {"տասը", "10"}, {"ինը", "9"},
                {"ութ", "8"}, {"յոթ", "7"}, {"վեց", "6"}, {"հինգ", "5"}, {"չորս", "4"}, {"երեք", "3"}, {"երկու", "2"}
        };
        for (String[] row : table) {
            words.put(row[0], Integer.parseInt(row[1]));
        }
        return words;
    }

    private static Map<String, Month> months() {
        Map<String, Month> map = new LinkedHashMap<>();
        String[][] table = {
                {"январ", "JANUARY"}, {"феврал", "FEBRUARY"}, {"март", "MARCH"}, {"апрел", "APRIL"}, {"ма[йя]", "MAY"},
                {"июн", "JUNE"}, {"июл", "JULY"}, {"август", "AUGUST"}, {"сентябр", "SEPTEMBER"},
                {"октябр", "OCTOBER"}, {"ноябр", "NOVEMBER"}, {"декабр", "DECEMBER"},
                {"jan", "JANUARY"}, {"feb", "FEBRUARY"}, {"mar", "MARCH"}, {"apr", "APRIL"}, {"may", "MAY"},
                {"jun", "JUNE"}, {"jul", "JULY"}, {"aug", "AUGUST"}, {"sep", "SEPTEMBER"}, {"oct", "OCTOBER"},
                {"nov", "NOVEMBER"}, {"dec", "DECEMBER"},
                {"հունվար", "JANUARY"}, {"փետրվար", "FEBRUARY"}, {"մարտ", "MARCH"}, {"ապրիլ", "APRIL"},
                {"մայիս", "MAY"}, {"հունիս", "JUNE"}, {"հուլիս", "JULY"}, {"օգոստոս", "AUGUST"},
                {"սեպտեմբեր", "SEPTEMBER"}, {"հոկտեմբեր", "OCTOBER"}, {"նոյեմբեր", "NOVEMBER"}, {"դեկտեմբեր", "DECEMBER"}
        };
        for (String[] row : table) {
            map.put(row[0], Month.valueOf(row[1]));
        }
        return map;
    }

    private static Map<TripInterest, Pattern> interests() {
        Map<TripInterest, Pattern> map = new LinkedHashMap<>();
        map.put(TripInterest.NATURE, Pattern.compile(
                "природ|(?<!\\p{L})лес(?!т)|поход|треккинг|хайкинг|водопад|ущель|nature|hik(?:e|ing)|forest|outdoor|trek|waterfall|canyon|բնությ|անտառ|արշավ|ջրվեժ|կիրճ", FLAGS));
        map.put(TripInterest.MONASTERY, Pattern.compile(
                "монастыр|храм|церк|собор|monaster|church|temple|cathedral|վանք|վանքեր|եկեղեց|տաճար", FLAGS));
        map.put(TripInterest.WINE, Pattern.compile("(?<!\\p{L})вин(?:о|а|у|ом|ные|ный|ная|ам|одел|ные)|wine|winer|vineyard|գինի|գինու|գինեգործ", FLAGS));
        map.put(TripInterest.LAKE, Pattern.compile("озер|(?<!\\p{L})lakes?" + "(?!\\p{L})|լիճ|լճ", FLAGS));
        map.put(TripInterest.MOUNTAINS, Pattern.compile(
                "(?<!\\p{L})гор(?:ы|ах|ам|ой|у|а)?(?!\\p{L})|горн(?:ые|ый|ая|ых|ого)|mountain|peaks?(?!\\p{L})|alpine|լեռ|սարեր|սարեր", FLAGS));
        map.put(TripInterest.SKI, Pattern.compile("лыж|горнолыж|сноуборд|(?<!\\p{L})ski|snowboard|դահուկ", FLAGS));
        map.put(TripInterest.SPA, Pattern.compile("(?<!\\p{L})спа(?!\\p{L})|термал|минеральн|санатор|(?<!\\p{L})spa(?!\\p{L})|thermal|wellness|hot\\s+spring|սպա|առողջարան|հանքային", FLAGS));
        map.put(TripInterest.CITY, Pattern.compile("(?<!\\p{L})город(?:а|е|ской|ские|ам)?(?!\\p{L})|музе|прогулк\\p{L}*\\s+по\\s+город|(?<!\\p{L})city|cities|urban|museum|nightlife|քաղաք|թանգարան", FLAGS));
        map.put(TripInterest.HISTORY, Pattern.compile("истор|древн|крепост|археолог|histor|ancient|fortress|archaeolog|ruins|պատմ|ամրոց|հնագույն|հին\\s+", FLAGS));
        map.put(TripInterest.FOOD, Pattern.compile("(?<!\\p{L})ед[аеы](?!\\p{L})|кухн|гастро|вкусн|(?<!\\p{L})food|cuisine|gastro|culinar|eat(?:ing)?(?!\\p{L})|խոհանոց|ուտելիք|ճաշատեսակ", FLAGS));
        return map;
    }
}
