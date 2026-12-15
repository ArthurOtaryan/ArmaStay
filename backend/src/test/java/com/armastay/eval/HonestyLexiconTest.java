package com.armastay.eval;

import com.armastay.entity.MentionStance;
import com.armastay.honesty.HonestyAspect;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The keyword baseline of the honesty experiment: promises and votes in three languages, and its known blind spot. */
class HonestyLexiconTest {

    @Test
    void findsPromisesInThreeLanguages() {
        assertEquals(List.of(HonestyAspect.WIFI, HonestyAspect.KITCHEN_EQUIPMENT),
                HonestyLexicon.promises("Cozy studio with fast Wi-Fi and a fully equipped kitchen."));
        assertTrue(HonestyLexicon.promises("Тихая квартира в спокойном районе.").contains(HonestyAspect.NOISE));
        assertTrue(HonestyLexicon.promises("Անվճար կայանատեղի բակում").contains(HonestyAspect.PARKING));
    }

    @Test
    void negativeCueInTheSentenceMakesAVoteAgainst() {
        assertEquals(Map.of(HonestyAspect.WIFI, MentionStance.CONTRADICTS), HonestyLexicon.votes("Wi-Fi was painfully slow."));
        assertEquals(MentionStance.SUPPORTS, HonestyLexicon.votes("Очень чисто, Wi-Fi быстрый.").get(HonestyAspect.WIFI));
        assertEquals(MentionStance.CONTRADICTS, HonestyLexicon.votes("Wi-Fi-ն շատ դանդաղ էր։").get(HonestyAspect.WIFI));
    }

    @Test
    void sarcasmFoolsTheKeywords() {
        // "quiet" in quotes reads as praise: the blind spot the LLM methods are compared on.
        assertEquals(MentionStance.SUPPORTS, HonestyLexicon.votes("Oh yes, very \"quiet\" indeed").get(HonestyAspect.NOISE));
    }
}
