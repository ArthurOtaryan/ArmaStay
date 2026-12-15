package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.amenities.AmenityCatalog;
import com.armastay.honesty.HonestyAspect;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Deterministic wording of the evidence in a tool result (CON-3), ru/hy/en. Every number printed here is a field of
 * that result; nothing is computed or phrased by the model.
 */
public final class ConciergeChatText {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM");

    private ConciergeChatText() {
    }

    /** "🎵 1,8 км до площадки · 🤫 тишина: подтвердили 4 из 5 гостей · 🟢 обычная цена · 🛡 защита событием". */
    public static Optional<String> line(JsonNode room, QueryLanguage language) {
        JsonNode evidence = room.path("evidence");
        if (!evidence.isObject()) {
            return Optional.empty();
        }
        List<String> parts = new ArrayList<>();
        if (evidence.path("venueKm").isNumber()) {
            String km = number(evidence.path("venueKm").asDouble(), language);
            parts.add(pick(language, "🎵 " + km + " км до площадки", "🎵 " + km + " կմ մինչև վայրը", "🎵 " + km + " km to the venue"));
        }
        for (JsonNode proof : evidence.path("proofs")) {
            HonestyAspect.parse(proof.path("aspect").asText()).ifPresent(aspect ->
                    parts.add(proof(aspect, proof.path("confirmed").asInt(), proof.path("total").asInt(), language)));
        }
        Optional<String> light = PriceFairnessChatText.line(room.path("priceFairness"), language);
        if (light.isPresent()) {
            parts.add(light.get());
        } else if (evidence.path("usualPrice").asBoolean(false)) {
            parts.add(pick(language, "🟢 обычная цена", "🟢 սովորական գին", "🟢 usual price"));
        }
        if (evidence.path("protection").asBoolean(false)) {
            parts.add(pick(language, "🛡 защита событием", "🛡 միջոցառման պաշտպանություն", "🛡 event protection"));
        }
        return parts.isEmpty() ? Optional.empty() : Optional.of(String.join(" · ", parts));
    }

    /** "📅 10.12–12.12 дешевле на 40 $, жильё свободно". */
    public static Optional<String> cheaper(JsonNode room, QueryLanguage language) {
        JsonNode cheaper = room.path("evidence").path("cheaper");
        if (!cheaper.isObject()) {
            return Optional.empty();
        }
        Optional<LocalDate> from = date(cheaper.path("checkIn"));
        Optional<LocalDate> to = date(cheaper.path("checkOut"));
        if (from.isEmpty() || to.isEmpty() || !cheaper.path("saving").isNumber()) {
            return Optional.empty();
        }
        String dates = DAY.format(from.get()) + "–" + DAY.format(to.get());
        String saving = new BigDecimal(cheaper.path("saving").asText()).stripTrailingZeros().toPlainString();
        return Optional.of(pick(language,
                "📅 " + dates + " — дешевле на " + saving + " USD, жильё свободно",
                "📅 " + dates + "՝ " + saving + " USD-ով էժան, կացարանն ազատ է",
                "📅 " + dates + " — " + saving + " USD cheaper, the stay is free then"));
    }

    /** "⚠️ Гости пишут иначе: тишина / шум (3 из 4)". */
    public static Optional<String> flags(JsonNode room, QueryLanguage language) {
        List<String> parts = new ArrayList<>();
        for (JsonNode flag : room.path("honestyFlags")) {
            HonestyAspect.parse(flag.path("aspect").asText()).ifPresent(aspect -> parts.add(label(aspect, language)
                    + " (" + ofTotal(flag.path("contradicting").asInt(), flag.path("total").asInt(), language) + ")"));
        }
        return parts.isEmpty() ? Optional.empty() : Optional.of(pick(language,
                "⚠️ Гости пишут не то, что обещает хозяин: ",
                "⚠️ Հյուրերն այլ բան են գրում, քան խոստանում է տանտերը՝ ",
                "⚠️ Guests disagree with the host's promise: ") + String.join(", ", parts));
    }

    /** One line per listing that fits otherwise but was left out because guests disproved its promise. */
    public static List<String> excluded(JsonNode data, QueryLanguage language) {
        List<String> lines = new ArrayList<>();
        for (JsonNode item : data.path("excludedContradicted")) {
            Optional<HonestyAspect> aspect = HonestyAspect.parse(item.path("aspect").asText());
            if (aspect.isEmpty()) {
                continue;
            }
            String name = item.path("name").asText("");
            String link = item.hasNonNull("pagePath") ? "[" + name + "](" + item.get("pagePath").asText() + ")" : name;
            String numbers = ofTotal(item.path("contradicting").asInt(), item.path("total").asInt(), language);
            String topic = label(aspect.get(), language);
            lines.add(pick(language,
                    "🚫 Не предлагаю " + link + ": хозяин обещает («" + topic + "»), но " + numbers + " гостей пишут иначе.",
                    "🚫 Չեմ առաջարկում " + link + "․ տանտերը խոստանում է («" + topic + "»), բայց հյուրերի " + numbers + " այլ բան են գրում։",
                    "🚫 Not offering " + link + ": the host promises it (“" + topic + "”), but " + numbers + " guests say otherwise."));
        }
        return lines;
    }

    /** "Мешает условие «…»: без него есть 5 вариантов. Показать? Напишите «да»." */
    public static Optional<String> relaxation(JsonNode data, QueryLanguage language) {
        JsonNode relaxation = data.path("relaxation");
        if (!relaxation.isObject()) {
            return Optional.empty();
        }
        String condition = condition(relaxation.path("field").asText(), relaxation.path("value").asText(""), language);
        long count = relaxation.path("count").asLong();
        return Optional.of(pick(language,
                "По всем условиям сразу ничего нет. Мешает условие «" + condition + "»: без него вариантов — " + count
                        + ". Показать? Напишите «да».",
                "Բոլոր պայմաններով միաժամանակ տարբերակ չկա։ Խանգարում է «" + condition + "» պայմանը․ առանց դրա կա " + count
                        + " տարբերակ։ Ցո՞ւյց տալ։ Գրեք «այո»։",
                "Nothing matches all conditions at once. The blocking condition is “" + condition + "”: options without it: "
                        + count + ". Show them? Say “yes”."));
    }

    /** The answer to "what do guests confirm about this listing" (get_listing_honesty). */
    public static Optional<String> honesty(JsonNode data, QueryLanguage language) {
        if (!data.has("honestyRoomId")) {
            return Optional.empty();
        }
        String name = data.path("hotelName").asText("");
        StringBuilder reply = new StringBuilder(name);
        if (!data.path("published").asBoolean(false)) {
            reply.append(pick(language, ": проверки по отзывам пока нет — гости мало писали об обещаниях хозяина.",
                    "․ կարծիքներով ստուգում դեռ չկա, հյուրերը քիչ են գրել տանտիրոջ խոստումների մասին։",
                    ": no review check yet — guests have written too little about what the host promises."));
        } else {
            if (data.path("honestyIndex").isNumber()) {
                int index = data.path("honestyIndex").asInt();
                reply.append(pick(language, ": честность объявления " + index + " из 100.",
                        "․ հայտարարության ազնվությունը՝ " + index + "՝ 100-ից։", ": listing honesty " + index + " of 100."));
            } else {
                reply.append(pick(language, ": обещания хозяина и отзывы.", "․ տանտիրոջ խոստումներն ու կարծիքները։",
                        ": the host's promises and the reviews."));
            }
            for (JsonNode row : data.path("confirmed")) {
                HonestyAspect.parse(row.path("aspect").asText()).ifPresent(aspect -> reply.append("\n✔ ").append(label(aspect, language))
                        .append(": ").append(pick(language, "подтвердили ", "հաստատել են ", "confirmed by "))
                        .append(ofTotal(row.path("supporting").asInt(), row.path("total").asInt(), language)));
            }
            for (JsonNode row : data.path("contradicted")) {
                HonestyAspect.parse(row.path("aspect").asText()).ifPresent(aspect -> {
                    reply.append("\n⚠️ ").append(label(aspect, language)).append(": ")
                            .append(pick(language, "пишут иначе ", "այլ բան են գրում ", "disagree: "))
                            .append(ofTotal(row.path("contradicting").asInt(), row.path("total").asInt(), language));
                    if (row.hasNonNull("quote")) {
                        reply.append(" — «").append(row.get("quote").asText()).append("»");
                    }
                });
            }
        }
        if (data.hasNonNull("pagePath")) {
            reply.append("\n[").append(pick(language, "Открыть", "Բացել", "Open room")).append("](")
                    .append(data.get("pagePath").asText()).append(")");
        }
        return Optional.of(reply.toString());
    }

    static String condition(String field, String value, QueryLanguage language) {
        return switch (field) {
            case "confirmedAspects" -> HonestyAspect.parse(value).map(aspect -> label(aspect, language)).orElse(value)
                    + pick(language, " — подтверждено гостями", "՝ հաստատված հյուրերի կողմից", " confirmed by guests");
            case "fairPriceOnly" -> pick(language, "только обычная цена", "միայն սովորական գին", "usual price only");
            case "eventProtection" -> pick(language, "защита событием", "միջոցառման պաշտպանություն", "event protection");
            case "amenities" -> AmenityCatalog.shared().find(value).map(amenity -> amenity.label(code(language))).orElse(value);
            case "maxRoomPrice" -> pick(language, "не дороже " + value + " USD за ночь", "գիշերը՝ մինչև " + value + " USD",
                    "up to " + value + " USD per night");
            default -> value;
        };
    }

    private static String proof(HonestyAspect aspect, int confirmed, int total, QueryLanguage language) {
        String icon = switch (aspect) {
            case NOISE -> "🤫";
            case CLEANLINESS -> "✨";
            case WIFI -> "📶";
            case LOCATION -> "📍";
            case VIEW -> "🌄";
            case PARKING -> "🚗";
            case BREAKFAST_FOOD -> "🥐";
            default -> "✔";
        };
        if (aspect == HonestyAspect.NOISE) {
            return icon + " " + pick(language, "тишину подтвердили " + confirmed + " из " + total + " гостей",
                    "լռությունը հաստատել է " + total + " հյուրից " + confirmed + "-ը",
                    "quiet confirmed by " + confirmed + " of " + total + " guests");
        }
        return icon + " " + label(aspect, language) + ": " + pick(language,
                "подтвердили " + confirmed + " из " + total + " гостей",
                "հաստատել է " + total + " հյուրից " + confirmed + "-ը",
                "confirmed by " + confirmed + " of " + total + " guests");
    }

    private static String ofTotal(int part, int total, QueryLanguage language) {
        return pick(language, part + " из " + total, total + "-ից " + part + "-ը", part + " of " + total);
    }

    private static String label(HonestyAspect aspect, QueryLanguage language) {
        return aspect.label(code(language));
    }

    private static String code(QueryLanguage language) {
        return language.name().toLowerCase(Locale.ROOT);
    }

    private static String number(double value, QueryLanguage language) {
        String text = String.format(Locale.US, "%.1f", value);
        return language == QueryLanguage.EN ? text : text.replace('.', ',');
    }

    /** "2026-12-10" or [2026,12,10], depending on how the mapper writes dates. */
    private static Optional<LocalDate> date(JsonNode node) {
        try {
            return node.isArray() && node.size() == 3
                    ? Optional.of(LocalDate.of(node.get(0).asInt(), node.get(1).asInt(), node.get(2).asInt()))
                    : Optional.of(LocalDate.parse(node.asText()));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    private static String pick(QueryLanguage language, String russian, String armenian, String english) {
        return switch (language) {
            case RU -> russian;
            case HY -> armenian;
            case EN -> english;
        };
    }
}
