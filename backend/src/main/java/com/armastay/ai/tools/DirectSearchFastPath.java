package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.intent.SearchIntent;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.ai.support.ListingDescriptionLocalizer;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.ai.support.StayDateRangeResolver.ResolvedStay;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Answers a concrete stay search from the database, without an LLM round.
 * Follow-ups that do not name a city stay on the normal agent path.
 */
@Component
public class DirectSearchFastPath {

    private static final int RESULT_LIMIT = 50;
    private static final int DISPLAY_LIMIT = 3;

    private static final Pattern STAY_CUE = Pattern.compile(
            "найд|ищу|хочу|нужн|номер|отел|дом|квартир|снять|find|look|need|want|room|hotel|house|stay|book|"
                    + "գտն|գտիր|ուզում|սենյակ|բնակարան|տուն|հյուրանոց|villa|cottage|коттедж"
    );
    private static final Pattern NEAR = Pattern.compile("рядом|ближе|near|closer|մոտ");
    private static final Pattern HOUSE = Pattern.compile("(?<!\\p{L})дом|коттедж|house|villa|cottage|տուն");
    private static final Pattern HOTEL = Pattern.compile("отел|номер|hotel|հյուրանոց");
    private static final Pattern GUESTS = Pattern.compile("(\\d+)\\s*(guest|adult|гост|взрос|հյուր)");
    private static final Pattern ONE_ROOM = Pattern.compile(
            "однокомнат|однушк|1-room|1 room|(?<![0-9])1\\s*[-–]?\\s*комнат|"
                    + "մեկ\\s*սենյակ|միասենյակ|մեկսենյակ|(?<![0-9])1\\s*սենյակ"
    );
    private static final Pattern TWO_ROOMS = Pattern.compile(
            "двух\\s*комнат|двухкомнат|двукомнат|двушк|2-room|2 room|(?<![0-9])2\\s*[-–]?\\s*комнат|(?<![0-9])2\\s*к(?!\\p{L})|"
                    + "երկու\\s*սենյակ|երկսենյակ|(?<![0-9])2\\s*սենյակ"
    );
    private static final Pattern THREE_ROOMS = Pattern.compile(
            "тр[её]х\\s*комнат|тр[её]хкомнат|тр[её]шк|3-room|3 room|(?<![0-9])3\\s*[-–]?\\s*комнат|"
                    + "երեք\\s*սենյակ|եռասենյակ|(?<![0-9])3\\s*սենյակ"
    );
    private static final Pattern FOUR_ROOMS = Pattern.compile(
            "четыр[её]х\\s*комнат|четыр[её]хкомнат|4-room|4 room|(?<![0-9])4\\s*[-–]?\\s*комнат|"
                    + "չորս\\s*սենյակ|քառասենյակ|(?<![0-9])4\\s*սենյակ"
    );
    private static final Pattern ARMENIA = Pattern.compile("армени|հայաստան|armenia");
    private static final Pattern COUNT_QUESTION = Pattern.compile("քանի|сколько|how many|քանիս");
    private static final Pattern CITY_FOLLOW_UP = Pattern.compile("(?<!\\p{L})իսկ|(?<!\\p{L})а\\s+в|and\\s+in|what\\s+about|instead|փոխարեն");
    private static final Pattern STRICT_LOCATION = Pattern.compile(
            "только\\s+в|строго\\s+в|только\\s+самом|only\\s+in|strictly\\s+in|միայն\\s+քաղաքում",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern STAR_WORD = Pattern.compile("зв[её]зд|stars?|աստղ");
    private static final Pattern GUEST_WORD = Pattern.compile("гост|guest|взрос|հյուր");
    private static final String RATING_NUMBER =
            "([1-5]|один|одна|одной|две|двух|два|три|тр[её]х|четыре|четыр[её]х|пять|пяти"
                    + "|one|two|three|four|five|մեկ|երկու|երեք|չորս|հինգ)";
    /** "от трёх", "не ниже 3", "от 3 до 5" — the first number is the floor. */
    private static final Pattern RATING_FLOOR = Pattern.compile(
            "(?:от|не\\s+ниже|минимум|не\\s+хуже|minimum|at\\s+least|from)\\s+" + RATING_NUMBER
                    + "(?:\\s+до\\s+" + RATING_NUMBER + ")?"
    );
    private static final Pattern RATING_FLOOR_WITH_DECIMAL = Pattern.compile(
            "(?:рейтинг(?:ом|а)?|оценк(?:а|у|ой)?|rating|score|վարկանիշ(?:ը|ով)?|գնահատական(?:ը|ով)?)?"
                    + "\\s*(?:от|не\\s+ниже|минимум|не\\s+хуже|at\\s+least|from)\\s+"
                    + "((?:\\d+(?:[.,]\\d+)?)|(?:один|одна|одной|две|двух|два|три|тр[её]х|четыре|четыр[её]х|пять|пяти|one|two|three|four|five|մեկ|երկու|երեք|չորս|հինգ))"
                    + "(?:\\s*(?:с\\s+половиной|and\\s+a\\s+half|ու\\s+կես))?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern RATING_ARMENIAN_FLOOR = Pattern.compile(
            "(\\d+(?:[.,]\\d+)?)\\s*(?:և|եւ)\\s*(?:բարձր|ավել)|"
                    + "(один|два|три|четыре|пять)\\s+(?:և|եւ)\\s*(?:բարձր|ավել)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern RATING_NUMBER_PLUS = Pattern.compile(
            "(?:рейтинг|оценк|rating|score|վարկանիշ|գնահատական)\\s*"
                    + "((?:\\d+(?:[.,]\\d+)?)|(?:один|два|три|четыре|пять|one|two|three|four|five|մեկ|երկու|երեք|չորս|հինգ))\\s*\\+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern RATING_CUE = Pattern.compile(
            "рейтинг|оценк|не\\s+хуже|rating|score|վարկանիշ|գնահատական|աստղ|зв[её]зд|stars?",
            Pattern.CASE_INSENSITIVE);
    /** "3+", "три плюс звёзд", "four stars". */
    private static final Pattern NUMBER_THEN_STARS = Pattern.compile(
            "(?<![0-9\\p{L}])" + RATING_NUMBER + "\\s*(?:\\+|плюс|plus)?\\s*(?:зв[её]зд|stars?|աստղ)"
    );
    private static final Pattern RATING_ABOVE = Pattern.compile(
            "(?:рейтинг(?:а|ом)?\\s+(?:выше|больше)|оценк(?:а|у)\\s+(?:выше|больше)|"
                    + "rating\\s+(?:above|over|higher\\s+than)|"
                    + "վարկանիշը?\\s+մեծ\\s+է)\\s*"
                    + "(\\d+(?:[.,]\\d+)?)"
                    + "|(?<!\\d)(\\d+(?:[.,]\\d+)?)\\s*[-–]?ից\\s+(?:բարձր|ավել)\\s+վարկանիշ",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PRICE_ABOVE = Pattern.compile(
            "(?<![0-9])(?:daily\\s+price|nightly\\s+price|price|цена|стоимость|օրական\\s+գին)\\s*"
                    + "(?:above|over|more\\s+than|больше|выше|дороже|ից\\s+բարձր|ից\\s+ավել)\\s*"
                    + "(?:\\$|usd|доллар(?:ов)?|դոլար)?\\s*(\\d+(?:[.,]\\d+)?)"
                    + "|(?<![0-9])(\\d+(?:[.,]\\d+)?)\\s*(?:\\$|usd|դոլար)?\\s*(?:or\\s+more|and\\s+up|ից\\s+բարձր|ից\\s+ավել)",
            Pattern.CASE_INSENSITIVE);

    /**
     * Nightly price ceiling: "до 100", "under $200", "дешевле 80", "не дороже 50", "մինչև 100", "100-ից ցածր".
     * Group 1 = strict word (below/less/cheaper), group 2 = inclusive word, group 3/4 = number.
     */
    private static final Pattern PRICE_BELOW = Pattern.compile(
            "(?<!\\p{L})(?:(under|below|less\\s+than|cheaper\\s+than|дешевле|меньше|ниже|ցածր|էժան)"
                    + "|(up\\s+to|at\\s+most|max(?:imum)?|no\\s+more\\s+than|до|не\\s+дороже|не\\s+больше|не\\s+более|максимум|մինչև))"
                    + "\\s*(?:\\$|usd|доллар(?:ов|а)?|դոլար)?\\s*(\\d+(?:[.,]\\d+)?)"
                    + "|(?<![0-9])(\\d+(?:[.,]\\d+)?)\\s*(?:\\$|usd|դոլար)?\\s*[-–]?ից\\s+(?:ցածր|էժան)",
            Pattern.CASE_INSENSITIVE);
    /** Words after a number that make "до 15" a date, a night count, guests or stars rather than a price. */
    private static final Pattern NOT_A_PRICE_AFTER = Pattern.compile(
            "^\\s*(?:-?го\\b|январ|феврал|март|апрел|ма[йя]|июн|июл|август|сентябр|октябр|ноябр|декабр|числ"
                    + "|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec"
                    + "|ноч|сут|дн|дня|дней|night|day|гост|взрос|человек|чел\\b|guest|adult|people|person"
                    + "|зв[её]зд|star|балл|рейтинг|комнат|room|սենյակ|հյուր|գիշեր|օր\\b|աստղ"
                    + "|հունվար|փետրվար|մարտ|ապրիլ|մայիս|հունիս|հուլիս|օգոստոս|սեպտեմբեր|հոկտեմբեր|նոյեմբեր|դեկտեմբեր)");
    private static final Pattern CURRENCY_AFTER = Pattern.compile("^\\s*(?:\\$|usd|доллар|դոլար|драм|amd|֏)");
    /** "с 10 до 15", "от 3 до 5" — a range start right before "до". */
    private static final Pattern RANGE_START_BEFORE = Pattern.compile("(?:(?<!\\p{L})(?:с|от|from)\\s*\\d+|\\d)\\s*$");
    /** A budget for the whole trip is not a nightly cap; leave it to the model (totalBudget). */
    private static final Pattern TOTAL_BUDGET = Pattern.compile(
            "за\\s+вс[её]|в\\s+сумме|итого|на\\s+все\\s+(?:дни|ночи)|бюджет|total|in\\s+total|for\\s+the\\s+whole|budget"
                    + "|ընդհանուր|բյուջե");
    private static final Pattern DELUXE = Pattern.compile("deluxe|делюкс|де\\s*люкс|դելյուքս");
    private static final Pattern SUITE = Pattern.compile("suite|сюит|(?<!де)(?<!де\\s)(?<!полу)люкс|լյուքս");
    private static final Pattern STANDARD = Pattern.compile("standard|стандарт|ստանդարտ");

    private final CityAliasResolver cityAliasResolver;
    private final StayDateRangeResolver stayDateRangeResolver;
    private final AiToolExecutor aiToolExecutor;
    private final ObjectMapper objectMapper;
    private final LocationResolver locationResolver;
    private final ListingDescriptionLocalizer descriptionLocalizer;
    private final CityGeoCatalog demandPlaces = new CityGeoCatalog();
    private com.armastay.pricing.DemandService demandService;

    /** Optional, so tests that build the fast path by hand work without events. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setDemandService(com.armastay.pricing.DemandService demandService) {
        this.demandService = demandService;
    }

    /**
     * One line when the searched dates fall on an approved event near the searched town, nothing otherwise
     * (no invented urgency): "На эти даты рядом (Ереван): X (2026-11-28, Opera). Спрос выше обычного — цены могут вырасти."
     */
    Optional<String> demandLine(QueryLanguage language, List<String> cities, Map<String, Object> arguments) {
        if (demandService == null || cities.isEmpty()) {
            return Optional.empty();
        }
        Optional<CityGeoCatalog.CityCenter> center = demandPlaces.findCenter(cities.get(0));
        if (center.isEmpty()) {
            return Optional.empty();
        }
        try {
            java.time.LocalDate checkIn = java.time.LocalDate.parse(String.valueOf(arguments.get("checkInDate")));
            java.time.LocalDate checkOut = java.time.LocalDate.parse(String.valueOf(arguments.get("checkOutDate")));
            com.armastay.pricing.DemandService.StayDemand demand =
                    demandService.stayDemand(center.get().latitude(), center.get().longitude(), checkIn, checkOut);
            if (demand.nights().isEmpty()) {
                return Optional.empty();
            }
            String events = demand.nights().stream()
                    .flatMap(night -> night.events().stream())
                    .map(event -> event.title() + " (" + event.startsOn()
                            + (event.venueName() == null ? "" : ", " + event.venueName()) + ")")
                    .distinct()
                    .limit(2)
                    .collect(java.util.stream.Collectors.joining("; "));
            String place = cityAliasResolver.displayName(cities.get(0), language);
            return Optional.of(switch (language) {
                case RU -> "На эти даты рядом (" + place + "): " + events + ". Спрос выше обычного — цены могут вырасти.";
                case HY -> "Այս օրերին մոտակայքում (" + place + ")՝ " + events + "։ Պահանջարկը սովորականից բարձր է, գները կարող են աճել։";
                case EN -> "On these dates near " + place + ": " + events + ". Demand is higher than usual, prices may rise.";
            });
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    public DirectSearchFastPath(
            CityAliasResolver cityAliasResolver,
            StayDateRangeResolver stayDateRangeResolver,
            AiToolExecutor aiToolExecutor,
            ObjectMapper objectMapper
    ) {
        this.cityAliasResolver = cityAliasResolver;
        this.stayDateRangeResolver = stayDateRangeResolver;
        this.aiToolExecutor = aiToolExecutor;
        this.objectMapper = objectMapper;
        this.locationResolver = new LocationResolver(cityAliasResolver, new CityGeoCatalog());
        this.descriptionLocalizer = new ListingDescriptionLocalizer(cityAliasResolver);
    }

    /** A search read from text but not run yet. */
    private record Prepared(Map<String, Object> arguments, boolean dated, List<String> cities, boolean near, boolean armenia,
                            Integer apartmentRooms, Double minRating) {
    }

    public Optional<FastSearchAnswer> trySearch(String userText) {
        return prepare(userText).flatMap(search -> runSearch(userText, search.arguments(), search.dated(), search.cities(),
                search.near(), search.armenia(), search.apartmentRooms(), search.minRating()));
    }

    /** What {@link #trySearch} would search for, without searching (to keep it while one question is asked). */
    public Optional<Map<String, Object>> searchArguments(String userText) {
        return prepare(userText).map(search -> withoutLimit(search.arguments()));
    }

    /** The same for an intent; empty map when it has no filters. */
    public Map<String, Object> intentArguments(SearchIntent intent) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        if (intent.nearPlace() != null) {
            arguments.put("nearCity", intent.nearPlace());
        } else if (intent.city() != null) {
            arguments.put("city", intent.city());
        } else if (intent.marz() != null) {
            arguments.put("marz", intent.marz());
        }
        putFilters(arguments, intent);
        if (intent.checkIn() != null && intent.checkOut() != null) {
            arguments.put("checkInDate", intent.checkIn().toString());
            arguments.put("checkOutDate", intent.checkOut().toString());
        }
        return arguments;
    }

    /** Filters and full dates (no place) of a message, by the rules alone. */
    public Map<String, Object> filterArguments(String userText) {
        Map<String, Object> arguments = intentArguments(rulesFilters(userText));
        datesOfStay(userText).ifPresent(stay -> {
            arguments.put("checkInDate", stay.checkIn().toString());
            arguments.put("checkOutDate", stay.checkOut().toString());
        });
        return arguments;
    }

    public Optional<ResolvedStay> datesOfStay(String userText) {
        return stayDateRangeResolver.resolve(userText);
    }

    /** Dates are meant but do not give a check-in and a check-out (CON-4). */
    public boolean hasVagueDates(String userText) {
        return com.armastay.ai.support.ClarificationPolicy.vagueDates(userText, stayDateRangeResolver);
    }

    /** Only the place named in a text, as search arguments: an answer to "which town?". */
    public Map<String, Object> placeArguments(String userText) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        LocationResolver.Location location = locationResolver.resolve(userText).orElse(null);
        if (location == null) {
            return arguments;
        }
        switch (location.type()) {
            case "MARZ", "LANDMARK" -> {
                arguments.put("cityIn", location.cities());
                if (location.marz() != null) {
                    arguments.put("marz", location.marz());
                }
            }
            case "NEAR_CITY" -> {
                arguments.put("nearCity", location.cities().get(0));
                arguments.put("radiusKm", location.radiusKm());
            }
            default -> {
                List<String> cities = cityAliasResolver.findAllCanonicalInText(userText);
                if (cities.size() > 1) {
                    arguments.put("cityIn", cities);
                } else {
                    arguments.put("city", location.cities().get(0));
                }
            }
        }
        return arguments;
    }

    private static Map<String, Object> withoutLimit(Map<String, Object> arguments) {
        Map<String, Object> copy = new LinkedHashMap<>(arguments);
        copy.remove("limit");
        return copy;
    }

    private Optional<Prepared> prepare(String userText) {
        if (userText == null || userText.isBlank()) {
            return Optional.empty();
        }

        String lower = userText.toLowerCase(Locale.ROOT);
        LocationResolver.Location location = locationResolver.resolve(userText).orElse(null);
        List<String> mentionedCities = cityAliasResolver.findAllCanonicalInText(userText);
        List<String> cities = location == null || ("CITY".equals(location.type()) && mentionedCities.size() > 1)
                ? mentionedCities
                : location.cities();
        boolean armenia = cities.isEmpty() && ARMENIA.matcher(lower).find();
        if (cities.isEmpty() && !armenia && location == null) {
            return Optional.empty();
        }

        Optional<ResolvedStay> stay = stayDateRangeResolver.resolve(userText);
        Optional<Integer> apartmentRooms = readApartmentRooms(lower);
        Optional<Double> minRating = readMinRating(lower);
        Optional<Double> minPrice = readMinimumPrice(lower);
        Optional<PriceCap> maxPrice = readMaximumPrice(lower);
        Optional<String> roomType = readRoomType(lower);
        if (TOTAL_BUDGET.matcher(lower).find()) {
            return Optional.empty();
        }
        if (RATING_CUE.matcher(lower).find() && minRating.isEmpty()) {
            return Optional.empty();
        }
        if (minRating.isEmpty() && STAR_WORD.matcher(lower).find()) {
            return Optional.empty();
        }
        if (stay.isEmpty() && apartmentRooms.isEmpty() && minRating.isEmpty()
                && minPrice.isEmpty() && maxPrice.isEmpty() && roomType.isEmpty()
                && wishesIn(userText).isEmpty()
                && !STAY_CUE.matcher(lower).find()) {
            if (location == null) {
                return Optional.empty();
            }
        }

        boolean near = location != null && "NEAR_CITY".equals(location.type());
        Map<String, Object> arguments = new LinkedHashMap<>();
        if (STRICT_LOCATION.matcher(lower).find()) {
            arguments.put("strictLocation", true);
        }
        if ("MARZ".equals(location == null ? null : location.type())
                || "LANDMARK".equals(location == null ? null : location.type())) {
            arguments.put("cityIn", cities);
            if (location != null && location.marz() != null) {
                arguments.put("marz", location.marz());
            }
        } else if (near) {
            arguments.put("nearCity", cities.get(0));
            arguments.put("radiusKm", location.radiusKm());
        } else if (cities.size() == 1) {
            arguments.put("city", cities.get(0));
        } else if (cities.size() > 1) {
            arguments.put("cityIn", cities);
        }
        if (HOUSE.matcher(lower).find()) {
            arguments.put("propertyKind", "HOUSE");
        } else if (HOTEL.matcher(lower).find()) {
            arguments.put("propertyKind", "HOTEL");
        }
        putPriceAndRoomType(arguments, lower);
        stay.ifPresent(resolved -> {
            arguments.put("checkInDate", resolved.checkIn().toString());
            arguments.put("checkOutDate", resolved.checkOut().toString());
        });
        readGuests(lower).ifPresent(guests -> arguments.put("minMaxAdults", guests));
        apartmentRooms.ifPresent(rooms -> arguments.put("apartmentRooms", rooms));
        minRating.ifPresent(rating -> {
            arguments.put("minAvgRating", rating);
            if (RATING_ABOVE.matcher(lower).find()) {
                arguments.put("ratingOperator", "GT");
            }
            arguments.put("sortBy", "AVG_RATING");
            arguments.put("sortDirection", "DESC");
        });
        minPrice.ifPresent(price -> {
            arguments.put("minRoomPrice", price);
            arguments.put("minPriceOperator", "GT");
        });
        com.armastay.ai.support.TrustWishLexicon.Wishes wishes = wishesIn(userText);
        putAmenities(arguments, com.armastay.ai.support.TrustWishLexicon.withoutCovered(
                List.copyOf(amenityCatalog.match(userText).wanted()), wishes.aspects()));
        putTrust(arguments, wishes.aspects(), Boolean.TRUE.equals(wishes.fairPrice()), Boolean.TRUE.equals(wishes.protection()));
        arguments.put("limit", RESULT_LIMIT);
        return Optional.of(new Prepared(arguments, stay.isPresent(), cities, near, armenia,
                apartmentRooms.orElse(null), minRating.orElse(null)));
    }

    /**
     * The same search and reply as {@link #trySearch}, but the filters come from the LLM-extracted intent.
     * Empty when the intent has no filters or the search tool rejects them (the caller then falls back).
     */
    public Optional<FastSearchAnswer> searchIntent(String userText, SearchIntent intent) {
        if (intent == null || !intent.hasSearchFilters()) {
            return Optional.empty();
        }
        Map<String, Object> arguments = new LinkedHashMap<>();
        List<String> cities = new ArrayList<>();
        boolean near = false;
        if (intent.nearPlace() != null) {
            arguments.put("nearCity", intent.nearPlace());
            cities.add(intent.nearPlace());
            near = true;
        } else if (intent.city() != null) {
            arguments.put("city", intent.city());
            cities.add(intent.city());
        } else if (intent.marz() != null) {
            arguments.put("marz", intent.marz());
        }
        putFilters(arguments, intent);
        boolean dated = intent.checkIn() != null && intent.checkOut() != null;
        if (dated) {
            arguments.put("checkInDate", intent.checkIn().toString());
            arguments.put("checkOutDate", intent.checkOut().toString());
        }
        if (arguments.isEmpty()) {
            // Only an event name: the event search (not a plain room search) has to answer that.
            return Optional.empty();
        }
        arguments.put("limit", RESULT_LIMIT);
        boolean armenia = cities.isEmpty() && intent.marz() == null;
        return runSearch(userText, arguments, dated, cities, near, armenia, intent.apartmentRooms(), intent.minRating());
    }

    /**
     * Rooms around an event's venue, for the event's days unless the guest gave other dates.
     * The reply opens with the event (name, dates, venue, source); each room shows its distance to the venue.
     */
    public Optional<FastSearchAnswer> searchNearEvent(String userText, SearchIntent intent, EventSearchTarget event) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("nearEventId", event.id());
        putFilters(arguments, intent);
        boolean ownDates = intent.checkIn() != null && intent.checkOut() != null;
        arguments.put("checkInDate", (ownDates ? intent.checkIn() : event.startsOn()).toString());
        arguments.put("checkOutDate", (ownDates ? intent.checkOut() : event.endsOn().plusDays(1)).toString());
        arguments.put("limit", RESULT_LIMIT);
        return runSearch(userText, arguments, true, List.of(), false, false, intent.apartmentRooms(), intent.minRating())
                .map(answer -> new FastSearchAnswer(answer.toolName(), answer.toolResultJson(),
                        eventHeader(QueryLanguage.detect(userText), event) + "\n" + withEventLinks(answer.reply(), event.id()),
                        answer.arguments()));
    }

    /** Filters of a message read by the rules alone (no place, no dates): for an event found without the model. */
    SearchIntent rulesFilters(String userText) {
        String lower = userText.toLowerCase(Locale.ROOT);
        com.armastay.ai.support.TrustWishLexicon.Wishes wishes = wishesIn(userText);
        String kind = HOUSE.matcher(lower).find() ? "HOUSE" : HOTEL.matcher(lower).find() ? "HOTEL" : null;
        return new SearchIntent(QueryLanguage.detect(userText).name(), null, null, null, null, null, null,
                readGuests(lower).orElse(null), null, readApartmentRooms(lower).orElse(null), kind,
                readRoomType(lower).orElse(null), readMaximumPrice(lower).map(PriceCap::value).orElse(null),
                readMinRating(lower).orElse(null), null, false, false, java.util.Set.of(),
                com.armastay.ai.support.TrustWishLexicon.withoutCovered(
                        List.copyOf(amenityCatalog.match(userText).wanted()), wishes.aspects()),
                List.copyOf(wishes.aspects()), Boolean.TRUE.equals(wishes.fairPrice()), Boolean.TRUE.equals(wishes.protection()));
    }

    /** The day or days a message names: a stay range, or one day as a one-night window. */
    Optional<ResolvedStay> datesIn(String userText) {
        return stayDateRangeResolver.resolve(userText)
                .or(() -> stayDateRangeResolver.singleDate(userText).map(day -> new ResolvedStay(day, day.plusDays(1))));
    }

    /** Room links found around an event carry it (?event=ID), so the booking form can link the stay to it (EVP-2). */
    static String withEventLinks(String reply, Long eventId) {
        if (reply == null || eventId == null) {
            return reply;
        }
        return reply.replaceAll("\\((" + java.util.regex.Pattern.quote(RoomChatLinkAppender.PAGE_PREFIX) + "\\d+)\\)", "($1?event=" + eventId + ")");
    }

    /** What the chat needs to know about an event to search around it and introduce it. */
    public record EventSearchTarget(Long id, String title, java.time.LocalDate startsOn, java.time.LocalDate endsOn,
                                    String city, String venueName, String sourceUrl) {
    }

    String eventHeader(QueryLanguage language, EventSearchTarget event) {
        String days = event.endsOn().equals(event.startsOn())
                ? event.startsOn().toString()
                : event.startsOn() + " – " + event.endsOn();
        String place = cityAliasResolver.displayName(event.city(), language);
        String where = event.venueName() == null ? place : event.venueName() + " (" + place + ")";
        String source = event.sourceUrl() == null ? "" : switch (language) {
            case RU -> " Источник: " + event.sourceUrl();
            case HY -> " Աղբյուր՝ " + event.sourceUrl();
            case EN -> " Source: " + event.sourceUrl();
        };
        return switch (language) {
            case RU -> "Событие: «" + event.title() + "», " + days + ", " + where + "." + source
                    + "\nЖильё рядом с площадкой на дни события, ближе — выше:";
            case HY -> "Միջոցառում՝ «" + event.title() + "», " + days + ", " + where + "։" + source
                    + "\nԿացարաններ վայրի մոտ միջոցառման օրերին, ամենամոտը՝ վերևում․";
            case EN -> "Event: “" + event.title() + "”, " + days + ", " + where + "." + source
                    + "\nStays near the venue for the event days, closest first:";
        };
    }

    /** The one amenity dictionary (AmenityCatalog) for the fast path, the intent schema and the tool schemas. */
    private final com.armastay.amenities.AmenityCatalog amenityCatalog =
            com.armastay.amenities.AmenityCatalog.shared();

    /** Amenities named in the text ("с кондиционером и парковкой", "կայանատեղիով"); "без парковки" is not one. */
    public com.armastay.amenities.AmenityCatalog.TextMatch amenitiesIn(String userText) {
        return amenityCatalog.match(userText);
    }

    private static void putAmenities(Map<String, Object> arguments, java.util.Collection<String> codes) {
        if (codes != null && !codes.isEmpty()) {
            arguments.put("amenities", new ArrayList<>(codes));
        }
    }

    /** "С удобствами: кондиционер, парковка." so the guest sees which conditions were applied. */
    public String amenityLine(QueryLanguage language, Object codes) {
        if (!(codes instanceof java.util.Collection<?> list) || list.isEmpty()) {
            return null;
        }
        String lang = switch (language) {
            case RU -> "ru";
            case HY -> "hy";
            case EN -> "en";
        };
        String names = list.stream()
                .map(code -> amenityCatalog.find(String.valueOf(code)).map(amenity -> amenity.label(lang)).orElse(String.valueOf(code)))
                .collect(java.util.stream.Collectors.joining(", "));
        return switch (language) {
            case RU -> "С удобствами: " + names + ".";
            case HY -> "Հարմարություններով՝ " + names + "։";
            case EN -> "With amenities: " + names + ".";
        };
    }

    /** concierge.enabled=false gives the chat as it was before task 07. */
    @org.springframework.beans.factory.annotation.Value("${concierge.enabled:true}")
    private boolean conciergeEnabled = true;
    @org.springframework.beans.factory.annotation.Value("${pricing.fairness.enabled:true}")
    private boolean fairPriceEnabled = true;

    public boolean isConciergeEnabled() {
        return conciergeEnabled;
    }

    /** "тихое, не переплатить, с защитой" (CON-2); a fair price wish needs the traffic light to be on. */
    public com.armastay.ai.support.TrustWishLexicon.Wishes wishesIn(String userText) {
        return usable(com.armastay.ai.support.TrustWishLexicon.match(userText));
    }

    /** What "убери условие про …" names. */
    public com.armastay.ai.support.TrustWishLexicon.Wishes wishTopicsIn(String userText) {
        return usable(com.armastay.ai.support.TrustWishLexicon.topics(userText));
    }

    private com.armastay.ai.support.TrustWishLexicon.Wishes usable(
            com.armastay.ai.support.TrustWishLexicon.Wishes wishes) {
        if (!conciergeEnabled) {
            return com.armastay.ai.support.TrustWishLexicon.Wishes.NONE;
        }
        return fairPriceEnabled ? wishes : new com.armastay.ai.support.TrustWishLexicon.Wishes(
                wishes.aspects(), wishes.negated(), null, wishes.protection());
    }

    private static void putTrust(Map<String, Object> arguments, java.util.Collection<com.armastay.honesty.HonestyAspect> aspects,
                                 boolean fairPrice, boolean protection) {
        if (!aspects.isEmpty()) {
            arguments.put("confirmedAspects", aspects.stream().map(Enum::name).toList());
        }
        if (fairPrice) {
            arguments.put("fairPriceOnly", true);
        }
        if (protection) {
            arguments.put("eventProtection", true);
        }
    }

    /** "Проверяю: тишина подтверждена гостями, обычная цена, защита событием." Null when nothing is checked. */
    public String trustLine(QueryLanguage language, Map<String, Object> arguments) {
        List<String> parts = new ArrayList<>();
        if (arguments.get("confirmedAspects") instanceof java.util.Collection<?> aspects) {
            String lang = language.name().toLowerCase(Locale.ROOT);
            for (Object value : aspects) {
                com.armastay.honesty.HonestyAspect.parse(String.valueOf(value)).ifPresent(aspect -> parts.add(switch (language) {
                    case RU -> "«" + aspect.label(lang) + "» — подтверждено гостями";
                    case HY -> "«" + aspect.label(lang) + "»՝ հաստատված հյուրերի կողմից";
                    case EN -> "“" + aspect.label(lang) + "” confirmed by guests";
                }));
            }
        }
        if (Boolean.TRUE.equals(arguments.get("fairPriceOnly"))) {
            parts.add(label(language, "только обычная цена (🟢)", "միայն սովորական գին (🟢)", "usual price only (🟢)"));
        }
        if (Boolean.TRUE.equals(arguments.get("eventProtection"))) {
            parts.add(label(language, "защита событием (🛡)", "միջոցառման պաշտպանություն (🛡)", "event protection (🛡)"));
        }
        if (parts.isEmpty()) {
            return null;
        }
        return label(language, "Условия: ", "Պայմաններ՝ ", "Conditions: ") + String.join("; ", parts)
                + (language == QueryLanguage.HY ? "։" : ".");
    }

    private static void putFilters(Map<String, Object> arguments, SearchIntent intent) {
        putAmenities(arguments, intent.amenities());
        putTrust(arguments, intent.confirmedAspects(), intent.fairPriceOnly(), intent.eventProtection());
        putIfPresent(arguments, "propertyKind", intent.propertyKind());
        if (!"HOUSE".equals(intent.propertyKind())) {
            putIfPresent(arguments, "roomType", intent.roomType());
        }
        if (intent.maxPrice() != null) {
            // "до 200" includes 200; the regex path only uses LT for an explicit "less than".
            arguments.put("maxRoomPrice", intent.maxPrice());
            arguments.put("maxPriceOperator", "LTE");
        }
        putIfPresent(arguments, "minMaxAdults", intent.adults());
        putIfPresent(arguments, "apartmentRooms", intent.apartmentRooms());
        if (intent.minRating() != null) {
            arguments.put("minAvgRating", intent.minRating());
            arguments.put("sortBy", "AVG_RATING");
            arguments.put("sortDirection", "DESC");
        }
        if (intent.sortBy() != null) {
            arguments.put("sortBy", intent.sortBy());
            arguments.put("sortDirection", "AVG_RATING".equals(intent.sortBy()) ? "DESC" : "ASC");
        }
    }

    private static void putIfPresent(Map<String, Object> arguments, String key, Object value) {
        if (value != null) {
            arguments.put(key, value);
        }
    }

    private Optional<FastSearchAnswer> runSearch(
            String userText,
            Map<String, Object> arguments,
            boolean dated,
            List<String> cities,
            boolean near,
            boolean armenia,
            Integer apartmentRooms,
            Double minRating
    ) {
        String toolName = dated
                ? AiToolNames.SEARCH_AVAILABLE_ROOMS
                : AiToolNames.SEARCH_ROOMS;

        try {
            String argumentsJson = objectMapper.writeValueAsString(arguments);
            String toolResultJson = aiToolExecutor.executeAsJson(toolName, argumentsJson);
            JsonNode root = objectMapper.readTree(toolResultJson);
            if (!root.path("success").asBoolean(false)) {
                return Optional.empty();
            }
            String reply = formatReply(
                    QueryLanguage.detect(userText),
                    cities,
                    near,
                    armenia,
                    apartmentRooms,
                    minRating,
                    root
            );
            String amenities = amenityLine(QueryLanguage.detect(userText), arguments.get("amenities"));
            if (amenities != null) {
                reply = amenities + "\n" + reply;
            }
            String trust = trustLine(QueryLanguage.detect(userText), arguments);
            if (trust != null) {
                reply = trust + "\n" + reply;
            }
            if (dated && !arguments.containsKey("nearEventId")) {
                Optional<String> demand = demandLine(QueryLanguage.detect(userText), cities, arguments);
                if (demand.isPresent()) {
                    reply = reply + "\n" + demand.get();
                }
            }
            return Optional.of(new FastSearchAnswer(toolName, toolResultJson, reply, arguments));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    /**
     * "and in Yerevan?" keeps the previous score and hotel/house filters, and only changes the city.
     */
    public Optional<FastSearchAnswer> tryCityFollowUp(String followUpText, String previousUserText) {
        if (followUpText == null || previousUserText == null || previousUserText.isBlank()) {
            return Optional.empty();
        }
        if (isCountQuestion(followUpText)) {
            return Optional.empty();
        }
        String cleanedFollowUp = followUpText.replace("՞", "").replace("?", "").trim();
        String followLower = cleanedFollowUp.toLowerCase(Locale.ROOT);
        List<String> cities = cityAliasResolver.findAllCanonicalInText(cleanedFollowUp);
        boolean shortCityOnly = cleanedFollowUp.length() <= 40
                && cities.size() == 1
                && readMinRating(followLower).isEmpty()
                && !STAY_CUE.matcher(followLower).find();
        if (!CITY_FOLLOW_UP.matcher(followLower).find() && !shortCityOnly) {
            return Optional.empty();
        }
        boolean armenia = cities.isEmpty() && ARMENIA.matcher(followLower).find();
        if ((cities.isEmpty() && !armenia) || cities.size() > 1) {
            return Optional.empty();
        }

        String previousLower = previousUserText.toLowerCase(Locale.ROOT);
        Optional<ResolvedStay> stay = stayDateRangeResolver.resolve(previousUserText);
        Optional<Integer> apartmentRooms = readApartmentRooms(previousLower);
        Optional<Double> minRating = readMinRating(previousLower);
        if (minRating.isEmpty() && STAR_WORD.matcher(previousLower).find()) {
            return Optional.empty();
        }
        if (stay.isEmpty() && apartmentRooms.isEmpty() && minRating.isEmpty() && !STAY_CUE.matcher(previousLower).find()) {
            return Optional.empty();
        }

        boolean near = cities.size() == 1 && NEAR.matcher(followLower).find();
        Map<String, Object> arguments = new LinkedHashMap<>();
        if (near) {
            arguments.put("nearCity", cities.get(0));
        } else if (cities.size() == 1) {
            arguments.put("city", cities.get(0));
        }
        if (HOUSE.matcher(previousLower).find()) {
            arguments.put("propertyKind", "HOUSE");
        } else if (HOTEL.matcher(previousLower).find()) {
            arguments.put("propertyKind", "HOTEL");
        }
        putPriceAndRoomType(arguments, previousLower);
        stay.ifPresent(resolved -> {
            arguments.put("checkInDate", resolved.checkIn().toString());
            arguments.put("checkOutDate", resolved.checkOut().toString());
        });
        readGuests(previousLower).ifPresent(guests -> arguments.put("minMaxAdults", guests));
        apartmentRooms.ifPresent(rooms -> arguments.put("apartmentRooms", rooms));
        minRating.ifPresent(rating -> {
            arguments.put("minAvgRating", rating);
            arguments.put("sortBy", "AVG_RATING");
            arguments.put("sortDirection", "DESC");
        });
        arguments.put("limit", RESULT_LIMIT);

        String toolName = stay.isPresent()
                ? AiToolNames.SEARCH_AVAILABLE_ROOMS
                : AiToolNames.SEARCH_ROOMS;
        return finish(followUpText, cities, near, armenia, apartmentRooms.orElse(null), minRating.orElse(null), toolName, arguments);
    }

    public boolean isCountQuestion(String userText) {
        return userText != null && COUNT_QUESTION.matcher(userText.toLowerCase(Locale.ROOT)).find();
    }

    public Optional<String> countReply(String userText, String toolJson) {
        if (!isCountQuestion(userText) || toolJson == null || toolJson.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode root = objectMapper.readTree(toolJson);
            JsonNode rooms = root.path("data").path("rooms");
            int shown = rooms.isArray() ? rooms.size() : 0;
            long total = root.path("data").path("totalCount").asLong(-1);
            if (total < 0) {
                total = root.path("data").path("count").asLong(shown);
            }
            if (total < 0) {
                return Optional.empty();
            }
            return Optional.of(countSentence(QueryLanguage.detect(userText), total, shown));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    public Optional<String> formatToolRooms(String userText, String toolJson) {
        if (toolJson == null || toolJson.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode root = objectMapper.readTree(toolJson);
            if (!root.path("data").path("rooms").isArray()) {
                return Optional.empty();
            }
            String lower = userText == null ? "" : userText.toLowerCase(Locale.ROOT);
            List<String> cities = cityAliasResolver.findAllCanonicalInText(userText);
            boolean armenia = cities.isEmpty() && ARMENIA.matcher(lower).find();
            boolean near = cities.size() == 1 && NEAR.matcher(lower).find();
            JsonNode savedCities = root.path("data").path("searchCities");
            if (cities.isEmpty() && savedCities.isArray() && !savedCities.isEmpty()) {
                // A "more" page: the location comes from the saved search, not from the word "ещё".
                List<String> fromSearch = new ArrayList<>();
                savedCities.forEach(city -> fromSearch.add(cityAliasResolver.resolve(city.asText())));
                cities = fromSearch;
                near = root.path("data").path("searchNear").asBoolean(false);
            }
            String reply = formatReply(
                    QueryLanguage.detect(userText),
                    cities,
                    near,
                    armenia,
                    readApartmentRooms(lower).orElse(null),
                    readMinRating(lower).orElse(null),
                    root
            );
            return Optional.of(reply);
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    /** The result of a rerun saved search; the place comes from the saved search, not from a short answer like "да". */
    public Optional<String> formatSavedSearch(QueryLanguage language, String toolJson, List<String> savedCities, boolean near) {
        try {
            JsonNode root = objectMapper.readTree(toolJson);
            if (!root.path("data").path("rooms").isArray()) {
                return Optional.empty();
            }
            List<String> cities = savedCities.stream().map(cityAliasResolver::resolve).toList();
            return Optional.of(formatReply(language, cities, near, false, null, null, root));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    /** get_listing_honesty in the user's language, word for word from the tool data (CON-3). */
    public Optional<String> formatListingHonesty(String userText, String toolJson) {
        try {
            return toolJson == null || toolJson.isBlank() ? Optional.empty()
                    : ConciergeChatText.honesty(objectMapper.readTree(toolJson).path("data"), QueryLanguage.detect(userText));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    /**
     * A failed tool call in the user's language. The model used to echo the error JSON.
     * With anyCause=false only failures with a known wording (unknown city) are answered.
     */
    public Optional<String> formatToolFailure(String userText, String toolJson, boolean anyCause) {
        if (toolJson == null || toolJson.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode root = objectMapper.readTree(toolJson);
            if (!root.path("success").isBoolean() || root.path("success").asBoolean()) {
                return Optional.empty();
            }
            QueryLanguage language = QueryLanguage.detect(userText);
            String message = root.path("message").asText("");
            if (message.startsWith("Invalid city")) {
                int listAt = message.indexOf("Allowed values:");
                List<String> known = listAt < 0 ? List.of() : java.util.Arrays.stream(
                                message.substring(listAt + "Allowed values:".length()).split(","))
                        .map(String::trim)
                        .filter(city -> !city.isEmpty())
                        .map(city -> cityAliasResolver.displayName(city, language))
                        .toList();
                String list = String.join(", ", known);
                return Optional.of(switch (language) {
                    case RU -> "Не знаю такого места в Армении, поэтому не могу искать рядом с ним. "
                            + (list.isEmpty() ? "Назовите ближайший город." : "Жильё есть в городах: " + list + ".");
                    case HY -> "Այդ վայրը չեմ ճանաչում, ուստի չեմ կարող որոնել դրա մոտ։ "
                            + (list.isEmpty() ? "Նշեք մոտակա քաղաքը։" : "Կացարաններ կան՝ " + list + "։");
                    case EN -> "I don't know that place, so I can't search near it. "
                            + (list.isEmpty() ? "Please name the nearest town." : "We have stays in: " + list + ".");
                });
            }
            if (!anyCause) {
                return Optional.empty();
            }
            return Optional.of(switch (language) {
                case RU -> "Не получилось выполнить поиск с этими условиями. Уточните город, даты или бюджет.";
                case HY -> "Այս պայմաններով որոնումը չստացվեց։ Ճշտեք քաղաքը, ամսաթվերը կամ բյուջեն։";
                case EN -> "I couldn't run the search with these filters. Please check the city, dates, or budget.";
            });
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    private Optional<FastSearchAnswer> finish(
            String replyText,
            List<String> cities,
            boolean near,
            boolean armenia,
            Integer apartmentRooms,
            Double minRating,
            String toolName,
            Map<String, Object> arguments
    ) {
        try {
            String argumentsJson = objectMapper.writeValueAsString(arguments);
            String toolResultJson = aiToolExecutor.executeAsJson(toolName, argumentsJson);
            JsonNode root = objectMapper.readTree(toolResultJson);
            if (!root.path("success").asBoolean(false)) {
                return Optional.empty();
            }
            String reply = formatReply(
                    QueryLanguage.detect(replyText),
                    cities,
                    near,
                    armenia,
                    apartmentRooms,
                    minRating,
                    root
            );
            return Optional.of(new FastSearchAnswer(toolName, toolResultJson, reply, arguments));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    private Optional<Integer> readGuests(String lower) {
        Matcher matcher = GUESTS.matcher(lower);
        if (!matcher.find()) {
            return Optional.empty();
        }
        int guests = Integer.parseInt(matcher.group(1));
        if (guests < 1 || guests > 20) {
            return Optional.empty();
        }
        return Optional.of(guests);
    }

    private Optional<Integer> readApartmentRooms(String lower) {
        if (FOUR_ROOMS.matcher(lower).find()) {
            return Optional.of(4);
        }
        if (THREE_ROOMS.matcher(lower).find()) {
            return Optional.of(3);
        }
        if (TWO_ROOMS.matcher(lower).find()) {
            return Optional.of(2);
        }
        if (ONE_ROOM.matcher(lower).find()) {
            return Optional.of(1);
        }
        return Optional.empty();
    }

    private Optional<Double> readMinRating(String lower) {
        boolean ratingContext = RATING_CUE.matcher(lower).find()
                || lower.contains("և բարձր")
                || lower.contains("եւ բարձր");
        if (ratingContext) {
            Matcher floorWithDecimal = RATING_FLOOR_WITH_DECIMAL.matcher(lower);
            if (floorWithDecimal.find()) {
                String token = floorWithDecimal.group(1);
                boolean half = floorWithDecimal.group().matches(".*(?:половиной|half|կես).*");
                return score(token, half);
            }
        }
        Matcher armenianFloor = RATING_ARMENIAN_FLOOR.matcher(lower);
        if (armenianFloor.find()) {
            return score(armenianFloor.group(1) != null ? armenianFloor.group(1) : armenianFloor.group(2));
        }
        Matcher numberPlus = RATING_NUMBER_PLUS.matcher(lower);
        if (numberPlus.find()) {
            return score(numberPlus.group(1), false);
        }
        Matcher above = RATING_ABOVE.matcher(lower);
        if (above.find()) {
            return score(above.group(1) != null ? above.group(1) : above.group(2));
        }
        if (STAR_WORD.matcher(lower).find()) {
            Matcher floor = RATING_FLOOR.matcher(lower);
            if (floor.find() && floorBelongsToStars(lower, floor)) {
                return score(floor.group(1), false);
            }
        }
        Matcher tied = NUMBER_THEN_STARS.matcher(lower);
        if (tied.find()) {
            return score(tied.group(1), false);
        }
        return Optional.empty();
    }

    private Optional<Double> readMinimumPrice(String lower) {
        Matcher matcher = PRICE_ABOVE.matcher(lower);
        if (!matcher.find()) {
            return Optional.empty();
        }
        String value = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
        try {
            return Optional.of(Double.parseDouble(value.replace(',', '.')));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    /** Nightly price ceiling, skipping dates ("до 15 октября"), ranges ("с 10 до 15") and counts ("до 3 гостей"). */
    Optional<PriceCap> readMaximumPrice(String lower) {
        Matcher matcher = PRICE_BELOW.matcher(lower);
        while (matcher.find()) {
            String value = matcher.group(3) != null ? matcher.group(3) : matcher.group(4);
            if (value == null) {
                continue;
            }
            String after = lower.substring(matcher.end());
            if (NOT_A_PRICE_AFTER.matcher(after).find()) {
                continue;
            }
            boolean currencyAfter = CURRENCY_AFTER.matcher(after).find();
            boolean inclusiveWord = matcher.group(2) != null;
            String before = lower.substring(0, matcher.start());
            if (inclusiveWord && !currencyAfter && RANGE_START_BEFORE.matcher(before).find()) {
                continue;
            }
            try {
                double cap = Double.parseDouble(value.replace(',', '.'));
                if (cap <= 0) {
                    continue;
                }
                // "до 100" / "up to 100" include 100; "under 100" / "дешевле 100" do not.
                return Optional.of(new PriceCap(cap, !inclusiveWord));
            } catch (NumberFormatException ignored) {
                // try the next match
            }
        }
        return Optional.empty();
    }

    Optional<String> readRoomType(String lower) {
        if (DELUXE.matcher(lower).find()) {
            return Optional.of("Deluxe");
        }
        if (SUITE.matcher(lower).find()) {
            return Optional.of("Suite");
        }
        if (STANDARD.matcher(lower).find()) {
            return Optional.of("Standard");
        }
        return Optional.empty();
    }

    private void putPriceAndRoomType(Map<String, Object> arguments, String lower) {
        readMaximumPrice(lower).ifPresent(cap -> {
            arguments.put("maxRoomPrice", cap.value());
            arguments.put("maxPriceOperator", cap.strict() ? "LT" : "LTE");
        });
        if (!"HOUSE".equals(arguments.get("propertyKind"))) {
            readRoomType(lower).ifPresent(type -> arguments.put("roomType", type));
        }
    }

    record PriceCap(double value, boolean strict) {
    }

    /** City named in a short follow-up ("а в Гюмри?", "and in Dilijan", "իսկ Սևանում"), or empty. */
    public Optional<FollowUpLocation> followUpLocation(String followUpText) {
        if (followUpText == null || isCountQuestion(followUpText)) {
            return Optional.empty();
        }
        String cleaned = followUpText.replace("՞", "").replace("?", "").trim();
        String lower = cleaned.toLowerCase(Locale.ROOT);
        List<String> cities = cityAliasResolver.findAllCanonicalInText(cleaned);
        if (cities.size() != 1) {
            return Optional.empty();
        }
        boolean shortCityOnly = cleaned.length() <= 40
                && readMinRating(lower).isEmpty()
                && !STAY_CUE.matcher(lower).find();
        if (!CITY_FOLLOW_UP.matcher(lower).find() && !shortCityOnly) {
            return Optional.empty();
        }
        return Optional.of(new FollowUpLocation(cities.get(0), NEAR.matcher(lower).find()));
    }

    /** True when the text names a place, i.e. it starts or redirects a search rather than paging. */
    public boolean mentionsLocation(String userText) {
        if (userText == null || userText.isBlank()) {
            return false;
        }
        return locationResolver.resolve(userText).isPresent()
                || !cityAliasResolver.findAllCanonicalInText(userText).isEmpty()
                || ARMENIA.matcher(userText.toLowerCase(Locale.ROOT)).find();
    }

    public record FollowUpLocation(String city, boolean near) {
    }

    /** "от 3 гостей ... 4 звезды" is a guest count. "от трёх до пяти звёзд" is a score floor. */
    private boolean floorBelongsToStars(String lower, Matcher floor) {
        if (floor.group(2) != null) {
            return true;
        }
        int end = Math.min(lower.length(), floor.end() + 16);
        String tail = lower.substring(floor.end(), end);
        Matcher stars = STAR_WORD.matcher(tail);
        if (!stars.find()) {
            return false;
        }
        Matcher guests = GUEST_WORD.matcher(tail);
        return !guests.find() || guests.start() > stars.start();
    }

    private Optional<Double> score(String token) {
        return score(token, false);
    }

    private Optional<Double> score(String token, boolean half) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String word = token.toLowerCase(Locale.ROOT);
        Double value = switch (word) {
            case "1", "один", "одна", "одной", "one", "մեկ" -> 1.0;
            case "2", "две", "двух", "два", "two", "երկու" -> 2.0;
            case "3", "три", "трех", "трёх", "three", "երեք" -> 3.0;
            case "4", "четыре", "четырех", "четырёх", "four", "չորս" -> 4.0;
            case "5", "пять", "пяти", "five", "հինգ" -> 5.0;
            default -> null;
        };
        if (value == null) {
            try {
                value = Double.parseDouble(word.replace(',', '.'));
            } catch (NumberFormatException exception) {
                return Optional.empty();
            }
        }
        double result = value + (half ? 0.5 : 0.0);
        return result < 1.0 || result > 5.0 ? Optional.empty() : Optional.of(result);
    }

    private String sizeLabel(QueryLanguage language, Integer apartmentRooms) {
        if (apartmentRooms == null) {
            return null;
        }
        return switch (language) {
            case RU -> switch (apartmentRooms) {
                case 1 -> "однокомнатных";
                case 2 -> "двухкомнатных";
                case 3 -> "трёхкомнатных";
                case 4 -> "четырёхкомнатных";
                default -> null;
            };
            case HY -> switch (apartmentRooms) {
                case 1 -> "մեկ սենյականոց";
                case 2 -> "երկսենյականոց";
                case 3 -> "եռասենյականոց";
                case 4 -> "քառասենյականոց";
                default -> null;
            };
            case EN -> switch (apartmentRooms) {
                case 1 -> "1-room";
                case 2 -> "2-room";
                case 3 -> "3-room";
                case 4 -> "4-room";
                default -> null;
            };
        };
    }

    private String wherePhrase(QueryLanguage language, List<String> cities, boolean near, boolean armenia) {
        if (armenia) {
            return switch (language) {
                case RU -> "в Армении";
                case HY -> "Հայաստանում";
                case EN -> "in Armenia";
            };
        }
        if (cities.isEmpty()) {
            return "";
        }
        if (near) {
            String name = cityAliasResolver.displayName(cities.get(0), language);
            return switch (language) {
                case RU -> "рядом с городом " + name;
                case HY -> name + "-ի մոտ";
                case EN -> "near " + name;
            };
        }
        if (cities.size() == 1) {
            String name = cityAliasResolver.displayName(cities.get(0), language);
            return switch (language) {
                case RU -> "в городе " + name;
                case HY -> name + "ում";
                case EN -> "in " + name;
            };
        }
        String separator = switch (language) {
            case RU -> " или ";
            case HY -> " կամ ";
            case EN -> " or ";
        };
        StringBuilder joined = new StringBuilder();
        for (String city : cities) {
            if (!joined.isEmpty()) {
                joined.append(separator);
            }
            String name = cityAliasResolver.displayName(city, language);
            joined.append(language == QueryLanguage.HY ? name + "ում" : name);
        }
        return switch (language) {
            case RU -> "в городах " + joined;
            case HY -> joined.toString();
            case EN -> "in " + joined;
        };
    }

    private String ratingBit(QueryLanguage language, Double rating) {
        if (rating == null) {
            return "";
        }
        int stars = rating.intValue();
        return switch (language) {
            case RU -> "с оценкой от " + stars + " ";
            case HY -> stars + " աստղ ";
            case EN -> "rated " + stars + "+ ";
        };
    }

    private String formatReply(
            QueryLanguage language,
            List<String> cities,
            boolean near,
            boolean armenia,
            Integer apartmentRooms,
            Double minRating,
            JsonNode root
    ) {
        JsonNode rooms = root.path("data").path("rooms");
        int count = rooms.isArray() ? Math.min(rooms.size(), DISPLAY_LIMIT) : 0;
        long total = root.path("data").path("totalCount").asLong(count);
        int pageStart = Math.max(1, root.path("data").path("pageStart").asInt(1));
        int pageEnd = pageStart + count - 1;
        String where = wherePhrase(language, cities, near, armenia);
        String size = sizeLabel(language, apartmentRooms);
        String sizeBit = size == null ? "" : size + " ";
        String stars = ratingBit(language, minRating);
        StringBuilder reply = new StringBuilder();
        JsonNode data = root.path("data");
        boolean fallbackSearch = data.path("fallbackSearch").asBoolean(false);
        boolean locationHasObjects = data.path("locationHasObjects").asBoolean(false);
        String requestedLocation = textOr(data, "requestedLocation", null);
        String fallbackOrigin = textOr(data, "fallbackOrigin", null);
        java.util.Optional<String> relaxation = count == 0 ? ConciergeChatText.relaxation(data, language) : Optional.empty();
        if (relaxation.isPresent()) {
            // Which condition blocks the search, instead of "nothing found" (CON-3).
            reply.append(relaxation.get());
            ConciergeChatText.excluded(data, language).forEach(line -> reply.append("\n").append(line));
            return reply.toString();
        }
        if (locationHasObjects) {
            reply.append(locationHasObjectsHeader(language, requestedLocation)).append("\n");
        }
        if (fallbackSearch) {
            reply.append(fallbackHeader(language, requestedLocation, fallbackOrigin, locationHasObjects))
                    .append("\n");
        }
        if (count == 0) {
            if (fallbackSearch) {
                double radius = data.path("fallbackRadiusKm").asDouble(100.0);
                return reply.append(switch (language) {
                    case RU -> "В радиусе " + String.format(Locale.US, "%.0f", radius)
                            + " км подходящих вариантов нет. Попробуйте расширить радиус, изменить фильтры или даты.";
                    case HY -> "Նշված " + String.format(Locale.US, "%.0f", radius)
                            + " կմ շառավղում համապատասխան տարբերակներ չկան։ Փորձեք ընդլայնել շառավիղը, փոխել ֆիլտրերը կամ ամսաթվերը։";
                    case EN -> "No matching options were found within " + String.format(Locale.US, "%.0f", radius)
                            + " km. Try a larger radius, different filters, or dates.";
                }).toString();
            }
            reply.append(switch (language) {
                case RU -> size == null && minRating == null
                        ? "По этим условиям ничего не нашлось" + (where.isBlank() ? "" : " " + where)
                        + ". Попробуйте другой город или другие даты."
                        : "Таких " + sizeBit + stars + where + " нет. Попробуйте другой город или другие даты.";
                case HY -> size == null && minRating == null
                        ? "Այս պայմաններով տարբերակ չկա" + (where.isBlank() ? "" : " " + where)
                        + "։ Փորձեք այլ քաղաք կամ այլ ամսաթվեր։"
                        : where + " " + sizeBit + stars + "չկա։ Փորձեք այլ քաղաք կամ այլ ամսաթվեր։";
                case EN -> size == null && minRating == null
                        ? "Nothing matches that search" + (where.isBlank() ? "" : " " + where)
                        + ". Try another city or different dates."
                        : "No " + sizeBit + stars + "stays " + where + ". Try another city or different dates.";
            });
            return reply.toString();
        }

        String found = pageStart > 1 ? switch (language) {
            case RU -> "Ещё " + count + " (" + pageStart + "–" + pageEnd + " из " + total + ") " + sizeBit + stars + where + ":";
            case HY -> where + " ևս " + count + " " + (size == null ? "տարբերակ" : size)
                    + " (" + pageStart + "–" + pageEnd + ", ընդամենը " + total + "):";
            case EN -> count + " more (" + pageStart + "–" + pageEnd + " of " + total + ") " + sizeBit + stars + where + ":";
        } : switch (language) {
            case RU -> total > count
                    ? "Нашёл "+ count + " из " + total + " " + sizeBit + stars + where + ":"
                    : "Нашёл " + count + " " + sizeBit + stars + where + ":";
            case HY -> total > count
                    ? where + " գտա " + count + " " + (size == null ? "տարբերակ" : size)
                    + (stars.isBlank() ? "" : " " + stars.trim()) + ", ընդամենը " + total + ":"
                    : where + " գտա " + count + " " + (size == null ? "տարբերակ" : size)
                    + (stars.isBlank() ? "" : " " + stars.trim()) + ":";
            case EN -> total > count
                    ? "Found " + count + " of " + total + " " + sizeBit + stars + where + ":"
                    : "Found " + count + " " + sizeBit + stars + where + ":";
        };
        // Without a city the header used to end in "из 9 :".
        reply.append(found.replaceAll("\\s+:", ":").replaceAll("\\s{2,}", " ").trim());

        String openLabel = switch (language) {
            case RU -> "Открыть";
            case HY -> "Բացել";
            case EN -> "Open room";
        };

        for (int index = 0; index < count; index++) {
            JsonNode room = rooms.get(index);
            String title = textOr(room, "hotelName", textOr(room, "roomType", "Stay"));
            String price = room.path("roomPrice").isMissingNode() || room.path("roomPrice").isNull()
                    ? null
                    : room.path("roomPrice").asText();
            String path = textOr(room, "pagePath", null);
            if (path == null && room.hasNonNull("id")) {
                path = RoomChatLinkAppender.pagePath(room.get("id").asLong());
            }
            reply.append("\n").append(pageStart + index).append(". ").append(title);
            appendRoomDetails(reply, language, room, !cities.isEmpty() || language != QueryLanguage.RU);
            if (price != null && !price.isBlank()) {
                reply.append("\n   ").append(priceLabel(language)).append(": ").append(price).append(" USD");
            }
            appendScore(reply, language, room, minRating != null);
            // The evidence line already holds the price colour.
            ConciergeChatText.line(room, language)
                    .or(() -> PriceFairnessChatText.line(room.path("priceFairness"), language))
                    .ifPresent(line -> reply.append("\n   ").append(line));
            ConciergeChatText.cheaper(room, language).ifPresent(line -> reply.append("\n   ").append(line));
            ConciergeChatText.flags(room, language).ifPresent(line -> reply.append("\n   ").append(line));
            if (path != null) {
                reply.append("\n   ").append(linkLabel(language, openLabel)).append(": [")
                        .append(openLabel).append("](").append(path).append(")");
            }
        }
        ConciergeChatText.excluded(data, language).forEach(line -> reply.append("\n").append(line));
        if (total > pageEnd) {
            reply.append("\n").append(switch (language) {
                case RU -> "Могу показать остальные варианты — напишите «ещё».";
                case HY -> "Կարող եմ ցույց տալ մնացած տարբերակները՝ գրեք «էլի»։";
                case EN -> "I can show the remaining options — say “more”.";
            });
        } else if (pageStart > 1) {
            reply.append("\n").append(switch (language) {
                case RU -> "Это все варианты по этому запросу.";
                case HY -> "Սրանք այս հարցման բոլոր տարբերակներն են։";
                case EN -> "That's every option for this search.";
            });
        }
        return reply.toString();
    }

    private String fallbackHeader(QueryLanguage language, String requested, String origin, boolean hasObjects) {
        String location = localizedLocation(requested, language);
        String place = localizedLocation(origin, language);
        return switch (language) {
            case RU -> (hasObjects ? "Ближайшие подходящие варианты находятся в " : "В " + location
                    + " вариантов нет. Ближайшие варианты находятся в ") + place + ":";
            case HY -> (hasObjects ? "Մոտակա համապատասխան տարբերակները " : "«" + location
                    + "»-ում տարբերակներ չկան։ Մոտակա տարբերակները ") + place + "ի շրջակայքում են։";
            case EN -> (hasObjects ? "The nearest matching options are around " : "There are no options in "
                    + location + ". The nearest options are around ") + place + ":";
        };
    }

    private String locationHasObjectsHeader(QueryLanguage language, String requested) {
        String location = localizedLocation(requested, language);
        return switch (language) {
            case RU -> "В " + location + " есть объекты, но они не подходят под остальные фильтры.";
            case HY -> location + "ում կան օբյեկտներ, բայց դրանք չեն համապատասխանում մյուս ֆիլտրերին։";
            case EN -> "There are listings in " + location + ", but none match the other filters.";
        };
    }

    /**
     * "ул. Туманяна, 20, Yerevan" is shown after the city already, so the trailing city goes.
     */
    private String withoutTrailingCity(String address, String city) {
        if (address == null || city == null) {
            return address;
        }
        String lowerAddress = address.toLowerCase(Locale.ROOT);
        for (QueryLanguage language : QueryLanguage.values()) {
            String suffix = ", " + cityAliasResolver.displayName(city, language).toLowerCase(Locale.ROOT);
            if (lowerAddress.endsWith(suffix) && address.length() > suffix.length()) {
                return address.substring(0, address.length() - suffix.length()).trim();
            }
        }
        return address;
    }

    private String localizedLocation(String value, QueryLanguage language) {
        if (value == null || value.isBlank()) {
            return language == QueryLanguage.EN ? "the requested location" : "указанной локации";
        }
        return cityAliasResolver.displayName(value, language);
    }

    private void appendRoomDetails(
            StringBuilder reply,
            QueryLanguage language,
            JsonNode room,
            boolean localizeLocations
    ) {
        String city = textOr(room, "city", null);
        String marz = textOr(room, "marz", null);
        String address = withoutTrailingCity(textOr(room, "address", null), city);
        String location = city;
        if (marz != null && !marz.equals(city)) {
            location = location == null ? marz : location + ", " + marz;
        }
        if (address != null) {
            location = location == null ? address : location + ", " + address;
        }
        if (location != null) {
            String localizedCity = localizeLocations ? cityAliasResolver.displayName(city, language) : city;
            String localizedMarz = localizeLocations ? cityAliasResolver.displayLocationName(marz, language) : marz;
            String localizedLocation = localizedCity;
            if (localizedMarz != null && !localizedMarz.equals(localizedCity)) {
                localizedLocation = localizedLocation == null ? localizedMarz : localizedLocation + ", " + localizedMarz;
            }
            if (address != null) {
                localizedLocation = localizedLocation == null ? address : localizedLocation + ", " + address;
            }
            reply.append("\n   ").append(label(language, "Город", "Քաղաք", "City")).append(": ").append(localizedLocation);
        }
        JsonNode distance = room.path("distanceKm");
        // Around an event the evidence line says the same distance as "km to the venue".
        if (distance.isNumber() && !room.path("evidence").path("venueKm").isNumber()) {
            reply.append("\n   ").append(label(language, "Расстояние", "Հեռավորություն", "Distance"))
                    .append(": ").append(String.format(Locale.US, "%.1f", distance.asDouble()))
                    .append(language == QueryLanguage.RU ? " км" : " km");
        }
        JsonNode rooms = room.path("apartmentRooms");
        if (rooms.isNumber()) {
            reply.append("\n   ").append(label(language, "Комнаты", "Սենյակներ", "Rooms"))
                    .append(": ").append(rooms.asInt());
        }
        String description = textOr(room, "roomDescription", null);
        if (description != null) {
            reply.append("\n   ").append(label(language, "Описание", "Նկարագրություն", "Description"))
                    .append(": ").append(descriptionLocalizer.localize(description, language, city));
        }
    }

    private String label(QueryLanguage language, String russian, String armenian, String english) {
        return switch (language) {
            case RU -> russian;
            case HY -> armenian;
            case EN -> english;
        };
    }

    private String priceLabel(QueryLanguage language) {
        return label(language, "Цена за сутки", "Օրական գին", "Nightly price");
    }

    private String linkLabel(QueryLanguage language, String fallback) {
        return label(language, "Ссылка", "Հղում", fallback);
    }

    private void appendScore(StringBuilder reply, QueryLanguage language, JsonNode room, boolean ratingRequired) {
        JsonNode average = room.path("avgRating");
        if (average.isMissingNode() || average.isNull() || !average.isNumber()) {
            if (!ratingRequired) {
                reply.append(" · ").append(noRatingLabel(language));
            }
            return;
        }
        long reviews = room.path("reviewCount").isNumber() ? room.path("reviewCount").asLong() : 0L;
        if (reviews < 1) {
            if (!ratingRequired) {
                reply.append(" · ").append(noRatingLabel(language));
            }
            return;
        }
        String score = String.format(Locale.US, "%.1f", average.asDouble());
        reply.append(switch (language) {
            case RU -> " · оценка " + score + " (" + reviews + " отз.)";
            case HY -> " · " + score + " (" + reviews + " կարծիք)";
            case EN -> " · rating " + score + " (" + reviews + " reviews)";
        });
    }

    private String noRatingLabel(QueryLanguage language) {
        return switch (language) {
            case RU -> "нет оценок";
            case HY -> "գնահատական չկա";
            case EN -> "no ratings";
        };
    }

    private String countSentence(QueryLanguage language, long total, int shown) {
        boolean partial = shown > 0 && shown < total;
        return switch (language) {
            case RU -> partial
                    ? "По этим условиям есть " + total + " вариантов. Показаны первые " + shown + "."
                    : "По этим условиям есть " + total + " вариантов.";
            case HY -> partial
                    ? "Այս պայմաններով կա " + total + " տարբերակ։ Ցույց եմ տվել առաջին " + shown + "-ը։"
                    : "Այս պայմաններով կա " + total + " տարբերակ։";
            case EN -> partial
                    ? "There are " + total + " matches. Showing the first " + shown + "."
                    : "There are " + total + " matches.";
        };
    }

    private String textOr(JsonNode node, String field, String fallback) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return fallback;
        }
        String text = value.asText();
        return text == null || text.isBlank() ? fallback : text;
    }

    public record FastSearchAnswer(String toolName, String toolResultJson, String reply, Map<String, Object> arguments) {
    }
}
