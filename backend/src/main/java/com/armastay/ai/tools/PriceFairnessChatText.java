package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.armastay.ai.support.QueryLanguage;

import java.util.Optional;

/**
 * One deterministic line for a room in a chat answer: the price traffic light (icon + words, so colour is never the
 * only signal) and its main reason. Nothing when there is not enough data to compare.
 */
public final class PriceFairnessChatText {

    private PriceFairnessChatText() {
    }

    public static Optional<String> line(JsonNode fairness, QueryLanguage language) {
        if (fairness == null || fairness.isMissingNode() || fairness.isNull() || !fairness.path("enoughData").asBoolean(false)) {
            return Optional.empty();
        }
        String color = fairness.path("color").asText("");
        int pct = fairness.path("deviationPct").asInt(0);
        boolean event = hasCode(fairness, "EVENT_DEMAND");
        boolean above = hasCode(fairness, "ABOVE_MARKET");
        boolean below = hasCode(fairness, "BELOW_MARKET");
        if ("GREEN".equals(color)) {
            return Optional.of(switch (language) {
                case RU -> "🟢 обычная цена" + (below ? " — дешевле похожих объявлений" : "");
                case HY -> "🟢 սովորական գին" + (below ? " — էժան է նմանատիպ հայտարարություններից" : "");
                case EN -> "🟢 usual price" + (below ? " — cheaper than similar listings" : "");
            });
        }
        if (!"YELLOW".equals(color) && !"RED".equals(color)) {
            return Optional.empty();
        }
        boolean red = "RED".equals(color);
        String reason = switch (language) {
            case RU -> event ? "событие рядом" : above ? "дороже похожих объявлений" : "";
            case HY -> event ? "մոտակա միջոցառում" : above ? "թանկ է նմանատիպ հայտարարություններից" : "";
            case EN -> event ? "an event nearby" : above ? "pricier than similar listings" : "";
        };
        String head = switch (language) {
            case RU -> (red ? "🔴 сильно выше обычного" : "🟡 выше обычного") + " на " + pct + "%";
            case HY -> (red ? "🔴 սովորականից շատ բարձր" : "🟡 սովորականից բարձր") + " " + pct + "%-ով";
            case EN -> (red ? "🔴 well above usual" : "🟡 above usual") + " by " + pct + "%";
        };
        return Optional.of(reason.isEmpty() ? head : head + " — " + reason);
    }

    private static boolean hasCode(JsonNode fairness, String code) {
        for (JsonNode node : fairness.path("reasonCodes")) {
            if (code.equals(node.asText())) {
                return true;
            }
        }
        return false;
    }
}
