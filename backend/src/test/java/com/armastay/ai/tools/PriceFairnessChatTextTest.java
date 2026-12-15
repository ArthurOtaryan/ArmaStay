package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.pricing.PriceFairnessService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PRC-2: the deterministic chat line for the price traffic light (icon + words + one reason). */
class PriceFairnessChatTextTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private JsonNode light(PriceFairnessService.Color color, boolean enough, Integer pct, String... codes) {
        return mapper.valueToTree(new PriceFairnessService.Light(1L, color, enough, pct, List.of(codes)));
    }

    @Test
    void threeColoursInThreeLanguagesWithOneReason() {
        assertEquals(Optional.of("🟢 обычная цена"), PriceFairnessChatText.line(light(PriceFairnessService.Color.GREEN, true, 3), QueryLanguage.RU));
        assertEquals(Optional.of("🟢 usual price — cheaper than similar listings"),
                PriceFairnessChatText.line(light(PriceFairnessService.Color.GREEN, true, -20, "BELOW_MARKET"), QueryLanguage.EN));
        assertEquals(Optional.of("🟡 выше обычного на 25% — дороже похожих объявлений"),
                PriceFairnessChatText.line(light(PriceFairnessService.Color.YELLOW, true, 25, "ABOVE_MARKET"), QueryLanguage.RU));
        assertEquals(Optional.of("🔴 well above usual by 45% — an event nearby"),
                PriceFairnessChatText.line(light(PriceFairnessService.Color.RED, true, 45, "EVENT_DEMAND", "ABOVE_MARKET"), QueryLanguage.EN),
                "the event is the main reason when both apply");
        assertEquals(Optional.of("🟡 սովորականից բարձր 20%-ով — մոտակա միջոցառում"),
                PriceFairnessChatText.line(light(PriceFairnessService.Color.YELLOW, true, 20, "EVENT_DEMAND"), QueryLanguage.HY));
    }

    @Test
    void nothingWithoutDataOrWithoutTheField() {
        assertTrue(PriceFairnessChatText.line(light(null, false, null), QueryLanguage.RU).isEmpty());
        assertTrue(PriceFairnessChatText.line(mapper.createObjectNode().path("priceFairness"), QueryLanguage.EN).isEmpty());
        assertTrue(PriceFairnessChatText.line(null, QueryLanguage.EN).isEmpty());
    }
}
