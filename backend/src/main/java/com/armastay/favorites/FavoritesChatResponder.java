package com.armastay.favorites;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.ai.support.ClarificationPolicy;
import com.armastay.ai.tools.AiToolExecutor;
import com.armastay.ai.tools.DirectSearchFastPath.FastSearchAnswer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * "Покажи моё избранное", "что из избранного свободно на 10–12 мая", "իմ նախընտրածները" (FAV-6): recognised by rules,
 * read with list_my_favorites, worded from its data. Works without the model; nothing is saved or removed from here.
 */
@Component
public class FavoritesChatResponder {

    private static final int SHOWN = 10;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM");
    private static final Pattern FAVORITES = Pattern.compile(
            "(?<!\\p{L})избранн(?:ое|ого|ом|ые|ых|ому)(?!\\p{L})|(?:мои|моё|мое|моих)\\s+сохран[её]нн\\p{L}*"
                    + "|(?<!\\p{L})favou?rites(?!\\p{L})|my\\s+(?:saved|favou?rite)\\s+(?:places|listings|stays|homes|rooms)"
                    + "|նախընտրած(?:ներ)?\\p{L}*|իմ\\s+պահպանած\\p{L}*",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final AiToolExecutor tools;
    private final StayDateRangeResolver dates;
    private final ObjectMapper objectMapper;
    private final boolean enabled;

    public FavoritesChatResponder(AiToolExecutor tools, StayDateRangeResolver dates, ObjectMapper objectMapper,
                                  @Value("${favorites.enabled:true}") boolean enabled) {
        this.tools = tools;
        this.dates = dates;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
    }

    public boolean looksLikeFavorites(String text) {
        return enabled && text != null && FAVORITES.matcher(text).find();
    }

    public Optional<FastSearchAnswer> answer(String text) {
        QueryLanguage language = QueryLanguage.detect(text);
        Optional<StayDateRangeResolver.ResolvedStay> stay = dates.resolve(text);
        if (ClarificationPolicy.vagueDates(text, dates)) {
            return Optional.of(new FastSearchAnswer(null, null, pick(language,
                    "На какие даты проверить? Напишите заезд и выезд, например: «что из избранного свободно 10–12 мая».",
                    "Ո՞ր ամսաթվերի համար ստուգեմ։ Գրեք մուտքի և մեկնման օրերը, օրինակ՝ «նախընտրածներից որն է ազատ մայիսի 10-12»։",
                    "Which dates should I check? Give check-in and check-out, for example: “which of my favorites are free 10–12 May”."), null));
        }
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("lang", language.name().toLowerCase(Locale.ROOT));
        stay.ifPresent(range -> {
            arguments.put("checkInDate", range.checkIn().toString());
            arguments.put("checkOutDate", range.checkOut().toString());
        });
        try {
            String json = tools.executeAsJson(AiToolNames.LIST_MY_FAVORITES, objectMapper.writeValueAsString(arguments));
            return format(json, language).map(reply -> new FastSearchAnswer(AiToolNames.LIST_MY_FAVORITES, json, reply, null));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    /** Words a list_my_favorites result; empty for any other or failed result. */
    public Optional<String> format(String toolJson, QueryLanguage language) {
        JsonNode root;
        try {
            root = objectMapper.readTree(toolJson == null ? "" : toolJson);
        } catch (Exception exception) {
            return Optional.empty();
        }
        JsonNode data = root.path("data");
        if (!root.path("success").asBoolean(false) || !data.path("favorites").isArray()) {
            return Optional.empty();
        }
        if (data.path("favorites").isEmpty()) {
            return Optional.of(pick(language,
                    "В избранном пока пусто. Нажмите ❤️ на понравившемся жилье, чтобы вернуться к нему позже.",
                    "Նախընտրածներում դեռ ոչինչ չկա։ Սեղմեք ❤️ ձեր հավանած կացարանի վրա, որպեսզի հետո վերադառնաք դրան։",
                    "You have no favorites yet. Tap ❤️ on a place you like to come back to it later."));
        }
        boolean dated = data.hasNonNull("checkInDate");
        List<JsonNode> open = new ArrayList<>();
        List<String> busy = new ArrayList<>();
        List<String> unavailable = new ArrayList<>();
        for (JsonNode card : data.path("favorites")) {
            if (!card.path("available").asBoolean(false)) {
                unavailable.add(card.path("title").asText(""));
            } else if (dated && !card.path("freeOnDates").asBoolean(false)) {
                busy.add(card.path("title").asText(""));
            } else {
                open.add(card);
            }
        }
        String range = dated ? DAY.format(LocalDate.parse(data.path("checkInDate").asText())) + "–"
                + DAY.format(LocalDate.parse(data.path("checkOutDate").asText())) : "";
        StringBuilder reply = new StringBuilder();
        if (!dated) {
            int total = data.path("favorites").size();
            reply.append(pick(language, "Ваше избранное (" + total + "):", "Ձեր նախընտրածները (" + total + ")՝", "Your favorites (" + total + "):"));
        } else if (open.isEmpty()) {
            reply.append(pick(language, "Из избранного на " + range + " ничего не свободно.",
                    range + " օրերին նախընտրածներից ազատ տարբերակ չկա։", "None of your favorites are free on " + range + "."));
        } else {
            reply.append(pick(language, "Из избранного свободно на " + range + " (" + open.size() + "):",
                    range + " օրերին նախընտրածներից ազատ են (" + open.size() + ")՝", "Your favorites free on " + range + " (" + open.size() + "):"));
        }
        for (int i = 0; i < Math.min(SHOWN, open.size()); i++) {
            appendCard(reply, i + 1, open.get(i), language);
        }
        if (open.size() > SHOWN) {
            int more = open.size() - SHOWN;
            reply.append("\n").append(pick(language, "И ещё " + more + " — в профиле, раздел «Моё избранное».",
                    "Եվս " + more + "՝ պրոֆիլի «Իմ նախընտրածները» բաժնում։", "And " + more + " more in your profile, “My favorites”."));
        }
        appendNames(reply, busy, pick(language, "Заняты на эти даты: ", "Այս օրերին զբաղված են՝ ", "Booked on these dates: "));
        appendNames(reply, unavailable, pick(language, "Сейчас недоступно: ", "Այժմ հասանելի չէ՝ ", "Not available now: "));
        return Optional.of(reply.toString());
    }

    private static void appendCard(StringBuilder reply, int number, JsonNode card, QueryLanguage language) {
        reply.append("\n").append(number).append(". ").append(card.path("title").asText(""));
        if (card.hasNonNull("city")) {
            reply.append(" · ").append(card.get("city").asText());
        }
        if (card.path("roomPrice").isNumber()) {
            reply.append("\n   ").append(money(card.get("roomPrice"))).append(pick(language, " USD за ночь", " USD մեկ գիշերը", " USD per night"));
        }
        if (card.path("avgRating").isNumber()) {
            reply.append(" · ★ ").append(String.format(Locale.US, "%.1f", card.get("avgRating").asDouble()));
        }
        if (card.path("priceDrop").isNumber()) {
            String drop = money(card.get("priceDrop"));
            reply.append("\n   ").append(pick(language, "↓ −" + drop + " USD с момента сохранения",
                    "↓ −" + drop + " USD՝ պահպանելուց ի վեր", "↓ −" + drop + " USD since you saved it"));
        }
        card.path("changes").forEach(change -> reply.append("\n   • ").append(change.asText()));
        if (card.hasNonNull("pagePath")) {
            reply.append("\n   [").append(pick(language, "Открыть", "Բացել", "Open room")).append("](").append(card.get("pagePath").asText()).append(")");
        }
    }

    private static void appendNames(StringBuilder reply, List<String> names, String label) {
        if (!names.isEmpty()) {
            reply.append("\n").append(label).append(String.join(", ", names.subList(0, Math.min(SHOWN, names.size()))))
                    .append(names.size() > SHOWN ? "…" : "");
        }
    }

    private static String money(JsonNode amount) {
        return new BigDecimal(amount.asText()).stripTrailingZeros().toPlainString();
    }

    private static String pick(QueryLanguage language, String russian, String armenian, String english) {
        return switch (language) {
            case RU -> russian;
            case HY -> armenian;
            case EN -> english;
        };
    }
}
