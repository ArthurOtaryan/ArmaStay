package com.armastay.trips;

import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.ai.tools.DirectSearchFastPath;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The chat's suggest_trip step (SUG-6): "Я 11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$"
 * → the stops with nights and one sentence about each place, the lodging price for the whole trip, events on the way,
 * the other variants, and a link that opens the trip on the map (a loop from the start town). Only suggests — the
 * guest books the whole route on the map page (task 06). The model only reads the message.
 */
@Component
public class TripChatResponder {

    public static final String TOOL_NAME = AiToolNames.SUGGEST_TRIP;
    private static final String CIRCLED = "①②③④⑤⑥⑦⑧⑨";
    /** Words that say "a trip through the country", not "a room in one town". */
    private static final Pattern TRIP_WORDS = Pattern.compile(
            "армени|по стране|маршрут|поездк|путешеств|предлож|armenia|trip|itinerar|route|travel|suggest|tour|"
                    + "հայաստան|երթուղի|ուղևորությ|ճամփորդ|առաջարկ", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final TripIntentExtractor extractor;
    private final TripRuleParser rules;
    private final TripSuggestionService suggestions;
    private final CityAliasResolver cityAliasResolver;
    private final Clock clock;
    private final boolean enabled;

    public TripChatResponder(TripIntentExtractor extractor, TripRuleParser rules, TripSuggestionService suggestions,
                             CityAliasResolver cityAliasResolver, Clock clock,
                             @Value("${trips.enabled:true}") boolean enabled) {
        this.extractor = extractor;
        this.rules = rules;
        this.suggestions = suggestions;
        this.cityAliasResolver = cityAliasResolver;
        this.clock = clock;
        this.enabled = enabled;
    }

    /**
     * A length of stay ("11 дней", "a week") plus either interests or a word about a trip through the country, and at
     * most one town named (two towns with nights are a route the guest already chose: plan_route).
     */
    public boolean looksLikeTrip(String text) {
        if (!enabled || text == null || text.isBlank()) {
            return false;
        }
        if (rules.nights(text) == null || cityAliasResolver.findAllCanonicalInText(text).stream().distinct().count() >= 2) {
            return false;
        }
        return !rules.interests(text).isEmpty() || TRIP_WORDS.matcher(text).find();
    }

    public Optional<DirectSearchFastPath.FastSearchAnswer> answer(String text) {
        TripRequest request = extractor.extract(text).request();
        QueryLanguage language = QueryLanguage.detect(text);
        TripSuggestionService.TripAnswer answer = suggestions.suggest(request);
        if (!answer.problems().isEmpty() && !answer.problems().contains("no_trip")) {
            return Optional.of(reply(ask(language, answer.problems())));
        }
        if (answer.variants().isEmpty()) {
            return Optional.of(reply(switch (language) {
                case RU -> "Под эти условия маршрут не складывается — попробуйте разрешить больше часов в дороге за день или другие даты.";
                case HY -> "Այս պայմաններով երթուղի չի ստացվում. փորձեք օրական ավելի շատ ժամ ճանապարհին կամ այլ օրեր։";
                case EN -> "No trip fits these limits — try allowing more hours on the road per day or other dates.";
            }));
        }
        return Optional.of(reply(format(language, answer)));
    }

    String format(QueryLanguage language, TripSuggestionService.TripAnswer answer) {
        String lang = language.name().toLowerCase();
        TripRequest request = answer.request();
        TripSuggestionService.Variant best = answer.variants().get(0);
        int nights = best.stops().stream().mapToInt(TripSuggestionService.StopView::nights).sum();
        LocalDate end = request.startDate().plusDays(nights);
        StringBuilder out = new StringBuilder(switch (language) {
            case RU -> "Предлагаю маршрут «" + profile(language, best.profile()) + "»: " + nights + " ноч., " + request.startDate()
                    + " → " + end + ", гостей: " + guests(request) + ", старт и финиш — " + town(answer.start(), language) + ".";
            case HY -> "Առաջարկում եմ «" + profile(language, best.profile()) + "» երթուղին՝ " + nights + " գիշեր, " + request.startDate()
                    + " → " + end + ", " + guests(request) + " հոգի, սկիզբն ու ավարտը՝ " + town(answer.start(), language) + "։";
            case EN -> "Here is a \"" + profile(language, best.profile()) + "\" trip: " + nights + " nights, " + request.startDate()
                    + " → " + end + ", " + guests(request) + " guests, starting and ending in " + town(answer.start(), language) + ".";
        });
        for (TripSuggestionService.StopView stop : best.stops()) {
            out.append("\n").append(CIRCLED.charAt(Math.min(stop.seq(), CIRCLED.length()) - 1)).append(' ')
                    .append(town(stop.town(), language)).append(" — ").append(nightsText(language, stop.nights()));
            if (!stop.places().isEmpty()) {
                TripSuggestionService.PlaceView first = stop.places().get(0);
                out.append(": ");
                // "Ереван — 2 ночи: Эчмиадзин — …": the place is named unless it is the town itself.
                if (!first.id().equalsIgnoreCase(stop.town())) {
                    out.append(first.name().get(lang)).append(" — ");
                }
                out.append(first.description().get(lang));
                if (stop.places().size() > 1) {
                    out.append(" (").append(also(language)).append(' ')
                            .append(stop.places().subList(1, stop.places().size()).stream()
                                    .map(place -> place.name().get(lang)).collect(Collectors.joining(", ")))
                            .append(')');
                }
            }
            for (TripSuggestionService.EventView event : stop.events()) {
                out.append("\n   ").append(switch (language) {
                    case RU -> "По пути: " + event.startsOn() + " — " + event.title();
                    case HY -> "Ճանապարհին՝ " + event.startsOn() + " — " + event.title();
                    case EN -> "On the way: " + event.startsOn() + " — " + event.title();
                });
            }
        }
        out.append("\n").append(switch (language) {
            case RU -> "Самый долгий переезд — " + hours(best.maxHopHours()) + " ч.";
            case HY -> "Ամենաերկար ճանապարհը՝ " + hours(best.maxHopHours()) + " ժ։";
            case EN -> "Longest drive: " + hours(best.maxHopHours()) + " h.";
        });
        out.append("\n").append(price(language, request, best));
        List<TripSuggestionService.Variant> others = answer.variants().subList(1, answer.variants().size());
        if (!others.isEmpty()) {
            out.append("\n").append(switch (language) {
                case RU -> "Другие варианты: ";
                case HY -> "Այլ տարբերակներ՝ ";
                case EN -> "Other options: ";
            }).append(others.stream().map(variant -> "[" + profile(language, variant.profile())
                    + (variant.price() == null ? "" : " — " + money(variant.price())) + "](" + variant.routeLink() + ")")
                    .collect(Collectors.joining(", ")));
        }
        out.append("\n[").append(switch (language) {
            case RU -> "Открыть на карте";
            case HY -> "Բացել քարտեզի վրա";
            case EN -> "Open on the map";
        }).append("](").append(best.routeLink()).append(')');
        return out.toString();
    }

    private String price(QueryLanguage language, TripRequest request, TripSuggestionService.Variant best) {
        if (best.price() == null) {
            String towns = best.noLodging().stream().map(town -> town(town, language)).collect(Collectors.joining(", "));
            return switch (language) {
                case RU -> "На эти даты нет свободного жилья: " + towns + " — на карте можно заменить остановку или сдвинуть даты.";
                case HY -> "Այս օրերին ազատ կացարան չկա՝ " + towns + ". քարտեզի վրա կարող եք փոխել կանգառը կամ օրերը։";
                case EN -> "Nothing free on these dates in " + towns + " — on the map you can swap the stop or shift the dates.";
            };
        }
        String total = money(best.price());
        if (!best.overBudget()) {
            return switch (language) {
                case RU -> "Жильё на всю поездку: " + total + (request.budgetTotalMax() == null ? "" : " — укладывается в " + money(request.budgetTotalMax())) + ".";
                case HY -> "Կացարանն ամբողջ ուղևորության համար՝ " + total + (request.budgetTotalMax() == null ? "" : ", տեղավորվում է " + money(request.budgetTotalMax()) + "-ի մեջ") + "։";
                case EN -> "Stays for the whole trip: " + total + (request.budgetTotalMax() == null ? "" : " — within " + money(request.budgetTotalMax())) + ".";
            };
        }
        String budget = money(request.budgetTotalMax());
        String honest = switch (language) {
            case RU -> "Честно: в " + budget + " не укладывается — самое дешёвое жильё на этот маршрут стоит " + total + ".";
            case HY -> "Անկեղծ ասած՝ " + budget + "-ի մեջ չի տեղավորվում. այս երթուղու ամենաէժան կացարանը " + total + " է։";
            case EN -> "Honestly: it does not fit " + budget + " — the cheapest stays for this trip cost " + total + ".";
        };
        TripSuggestionService.Shorter shorter = best.shorter();
        if (shorter == null) {
            return honest;
        }
        String dropped = shorter.droppedTowns().stream().map(town -> town(town, language)).collect(Collectors.joining(", "));
        return honest + " " + switch (language) {
            case RU -> "Без остановки " + dropped + " — " + shorter.nights() + " ноч. за " + money(shorter.price()) + ": [открыть](" + shorter.routeLink() + ").";
            case HY -> "Առանց " + dropped + "-ի՝ " + shorter.nights() + " գիշեր " + money(shorter.price()) + "-ով. [բացել](" + shorter.routeLink() + ")։";
            case EN -> "Without " + dropped + ": " + shorter.nights() + " nights for " + money(shorter.price()) + " — [open](" + shorter.routeLink() + ").";
        };
    }

    private static String ask(QueryLanguage language, List<String> problems) {
        boolean date = problems.stream().anyMatch(code -> code.startsWith("start_date"));
        boolean nights = problems.stream().anyMatch(code -> code.startsWith("nights"));
        return switch (language) {
            case RU -> date && nights ? "С какого числа и на сколько дней поездка?"
                    : date ? "С какого числа начинается поездка? Например: «с 5 июня»."
                    : nights ? "На сколько дней поездка? От 3 до 31 дня." : "Не понял запрос — уточните даты, гостей и бюджет.";
            case HY -> date && nights ? "Որ օրից և քանի՞ օրով է ուղևորությունը։"
                    : date ? "Որ օրից է սկսվում ուղևորությունը։ Օրինակ՝ «հունիսի 5-ից»։"
                    : nights ? "Քանի՞ օրով է ուղևորությունը։ 3-ից 31 օր։" : "Չհասկացա հարցումը. նշեք օրերը, հյուրերը և բյուջեն։";
            case EN -> date && nights ? "From which day, and for how many days?"
                    : date ? "From which day does the trip start? For example: \"from 5 June\"."
                    : nights ? "How many days is the trip? 3 to 31." : "I didn't get the request — tell me the dates, guests and budget.";
        };
    }

    private String town(String town, QueryLanguage language) {
        return cityAliasResolver.displayName(town, language);
    }

    private static String profile(QueryLanguage language, TripSuggester.Profile profile) {
        return switch (profile) {
            case BALANCED -> switch (language) { case RU -> "Сбалансированный"; case HY -> "Հավասարակշռված"; case EN -> "Balanced"; };
            case NATURE -> switch (language) { case RU -> "Природа"; case HY -> "Բնություն"; case EN -> "Nature"; };
            case CULTURE -> switch (language) { case RU -> "Культура"; case HY -> "Մշակույթ"; case EN -> "Culture"; };
        };
    }

    private static String nightsText(QueryLanguage language, int nights) {
        return switch (language) {
            case RU -> nights + (nights == 1 ? " ночь" : nights < 5 ? " ночи" : " ночей");
            case HY -> nights + " գիշեր";
            case EN -> nights + (nights == 1 ? " night" : " nights");
        };
    }

    private static String also(QueryLanguage language) {
        return switch (language) {
            case RU -> "ещё";
            case HY -> "նաև";
            case EN -> "also";
        };
    }

    private static int guests(TripRequest request) {
        return request.adultsOrOne() + request.childrenOrZero();
    }

    private static String hours(double value) {
        return String.valueOf(Math.round(value * 10) / 10.0);
    }

    private static String money(BigDecimal amount) {
        return amount == null ? "" : amount.setScale(0, RoundingMode.HALF_UP).toPlainString() + " USD";
    }

    private static DirectSearchFastPath.FastSearchAnswer reply(String text) {
        return new DirectSearchFastPath.FastSearchAnswer(TOOL_NAME, null, text, null);
    }

    @SuppressWarnings("unused")
    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
