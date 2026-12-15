package com.armastay.routes;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.ai.tools.DirectSearchFastPath;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The chat's plan_route step (RTE-6): "5 օր մայիսի 10-ից՝ Երևան 2 գիշեր, Դիլիջան 2, Սևան 1, 3 հոգի, մինչև 500$" →
 * a short answer (total and the three stays of the best variant) and a link that opens the route on the map.
 * Only plans — never holds or books. The model only parses the text; planning is {@link RoutePlanner}.
 */
@Component
public class RouteChatResponder {

    public static final String TOOL_NAME = "plan_route";
    private static final Pattern ROUTE_WORDS = Pattern.compile(
            "ноч|маршрут|потом|затем|night|route|then|itinerar|գիշեր|երթուղի|հետո|օր\\b|дн(я|ей)|days?\\b", Pattern.CASE_INSENSITIVE);

    private final CityAliasResolver cityAliasResolver;
    private final RouteIntentExtractor extractor;
    private final RoutePlanner planner;
    private final boolean enabled;

    public RouteChatResponder(CityAliasResolver cityAliasResolver, RouteIntentExtractor extractor, RoutePlanner planner,
                              @Value("${routes.enabled:true}") boolean enabled) {
        this.cityAliasResolver = cityAliasResolver;
        this.extractor = extractor;
        this.planner = planner;
        this.enabled = enabled;
    }

    /** Two or more towns and a word that speaks of a trip (nights, then, route…): worth parsing as a route. */
    public boolean looksLikeRoute(String text) {
        if (!enabled || text == null) {
            return false;
        }
        Set<String> towns = new LinkedHashSet<>(cityAliasResolver.findAllCanonicalInText(text));
        return towns.size() >= 2 && ROUTE_WORDS.matcher(text).find();
    }

    public Optional<DirectSearchFastPath.FastSearchAnswer> answer(String text) {
        Optional<RouteIntentExtractor.RouteDraft> draft = extractor.extract(text);
        if (draft.isEmpty()) {
            return Optional.empty(); // no provider: the ordinary chat path answers
        }
        QueryLanguage language = QueryLanguage.detect(text);
        RouteRequest request = draft.get().request();
        String link = link(request);
        if (!request.problems(java.time.LocalDate.now()).isEmpty()) {
            return Optional.of(reply(needMore(language, request) + "\n" + openLink(language, link)));
        }
        RoutePlan plan = planner.plan(request);
        if (!plan.missing().isEmpty()) {
            RoutePlan.MissingLeg missing = plan.missing().get(0);
            return Optional.of(reply(missingText(language, missing) + "\n" + openLink(language, link)));
        }
        if (plan.variants().isEmpty()) {
            return Optional.of(reply(needMore(language, request) + "\n" + openLink(language, link)));
        }
        RoutePlan.Variant best = plan.variants().get(0);
        StringBuilder out = new StringBuilder(summary(language, request, best, plan.overBudget()));
        for (RoutePlan.LegChoice leg : best.legs()) {
            out.append("\n").append(leg.seq()).append(". [").append(leg.title()).append("](/room-details-book/")
                    .append(leg.roomId()).append(") — ").append(cityAliasResolver.displayName(leg.place(), language))
                    .append(", ").append(leg.checkIn()).append(" → ").append(leg.checkOut()).append(", ")
                    .append(money(leg.price()));
        }
        out.append("\n").append(openLink(language, link));
        return Optional.of(reply(out.toString()));
    }

    /** Link that opens the planner with this route filled in and planned. */
    public static String link(RouteRequest request) {
        StringBuilder query = new StringBuilder("/route?");
        if (request.startDate() != null) {
            query.append("start=").append(request.startDate()).append('&');
        }
        query.append("adults=").append(request.adultsOrOne());
        if (request.childrenOrZero() > 0) {
            query.append("&children=").append(request.childrenOrZero());
        }
        String legs = request.legs() == null ? "" : request.legs().stream()
                .filter(leg -> leg.place() != null)
                .map(leg -> leg.place().replace(' ', '_') + ":" + (leg.nights() == null ? 1 : leg.nights()))
                .collect(Collectors.joining(","));
        query.append("&legs=").append(URLEncoder.encode(legs, StandardCharsets.UTF_8).replace("%3A", ":").replace("%2C", ","));
        if (request.budgetTotalMax() != null) {
            query.append("&budget=").append(request.budgetTotalMax().setScale(0, RoundingMode.HALF_UP).toPlainString());
        }
        if (request.preferences() != null && request.preferences().propertyKind() != null) {
            query.append("&kind=").append(request.preferences().propertyKind().toUpperCase(Locale.ROOT));
        }
        return query.toString();
    }

    private String summary(QueryLanguage language, RouteRequest request, RoutePlan.Variant best, boolean overBudget) {
        String stops = request.legs().stream()
                .map(leg -> cityAliasResolver.displayName(leg.place(), language) + " " + leg.nights())
                .collect(Collectors.joining(" → "));
        String total = money(best.totalPrice());
        String guests = String.valueOf(request.adultsOrOne() + request.childrenOrZero());
        return switch (language) {
            case RU -> "Маршрут " + stops + ", с " + request.startDate() + ", гостей: " + guests + ". Лучший вариант — "
                    + total + " за всё" + (overBudget ? " (в бюджет не уложиться, это самый близкий)" : "") + ":";
            case HY -> "Երթուղի " + stops + ", " + request.startDate() + "-ից, " + guests + " հոգի։ Լավագույն տարբերակը՝ "
                    + total + " ընդամենը" + (overBudget ? " (բյուջեի մեջ չի տեղավորվում, սա ամենամոտն է)" : "") + "։";
            case EN -> "Route " + stops + ", from " + request.startDate() + ", " + guests + " guests. Best option — "
                    + total + " in total" + (overBudget ? " (over budget, the closest one)" : "") + ":";
        };
    }

    private String missingText(QueryLanguage language, RoutePlan.MissingLeg missing) {
        String place = cityAliasResolver.displayName(missing.place(), language);
        String towns = missing.nearbyTowns().stream().map(town -> cityAliasResolver.displayName(town, language))
                .collect(Collectors.joining(", "));
        return switch (language) {
            case RU -> "На остановке " + missing.seq() + " (" + place + ") на эти даты всё занято."
                    + (towns.isEmpty() ? "" : " Рядом есть свободное жильё: " + towns + ".");
            case HY -> "Կանգառ " + missing.seq() + " (" + place + ") այս օրերին ազատ տեղ չկա։"
                    + (towns.isEmpty() ? "" : " Մոտակայքում ազատ է՝ " + towns + "։");
            case EN -> "Stop " + missing.seq() + " (" + place + ") is fully booked on these dates."
                    + (towns.isEmpty() ? "" : " Free nearby: " + towns + ".");
        };
    }

    private static String needMore(QueryLanguage language, RouteRequest request) {
        List<String> problems = request.problems(java.time.LocalDate.now());
        boolean date = problems.stream().anyMatch(code -> code.startsWith("start_date"));
        return switch (language) {
            case RU -> date ? "Понял маршрут, но не понял дату начала — откройте его на карте и выберите первую ночь."
                    : "Понял не всё в маршруте — проверьте остановки и ночи на карте.";
            case HY -> date ? "Երթուղին հասկացա, բայց ոչ սկզբի օրը. բացեք այն քարտեզի վրա և ընտրեք առաջին գիշերը։"
                    : "Երթուղուց ոչ ամեն ինչ հասկացա. ստուգեք կանգառներն ու գիշերները քարտեզի վրա։";
            case EN -> date ? "I got the route but not the start date — open it on the map and choose the first night."
                    : "I didn't get everything in the route — check the stops and nights on the map.";
        };
    }

    private static String openLink(QueryLanguage language, String link) {
        String label = switch (language) {
            case RU -> "Открыть маршрут на карте";
            case HY -> "Բացել երթուղին քարտեզի վրա";
            case EN -> "Open the route on the map";
        };
        return "[" + label + "](" + link + ")";
    }

    private static String money(BigDecimal amount) {
        return amount == null ? "" : amount.setScale(0, RoundingMode.HALF_UP).toPlainString() + " USD";
    }

    private static DirectSearchFastPath.FastSearchAnswer reply(String text) {
        return new DirectSearchFastPath.FastSearchAnswer(TOOL_NAME, null, text, null);
    }
}
