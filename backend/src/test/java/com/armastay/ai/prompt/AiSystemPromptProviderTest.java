package com.armastay.ai.prompt;

import com.armastay.ai.config.AiProperties;
import com.armastay.ai.config.ResponseLanguageMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class AiSystemPromptProviderTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private static final LocalDate TODAY = LocalDate.of(2026, 9, 2);

    private AiSystemPromptProvider provider;
    private AiProperties aiProperties;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        aiProperties.setResponseLanguageMode(ResponseLanguageMode.AUTO);
        aiProperties.setDefaultMinAvgRating(4.0);

        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE);
        provider = new AiSystemPromptProvider(aiProperties, clock);
    }

    @Test
    void getCompactSystemPrompt_tellsTheModelHowThreePlusStarsWork() {
        String prompt = provider.getCompactSystemPrompt(null);

        assertTrue(prompt.contains("minAvgRating=3"));
        assertTrue(prompt.contains("три плюс звёзд"));
        assertTrue(prompt.contains("no reviews"));
        assertTrue(prompt.contains("goodRating=true"));
    }

    @Test
    void getSystemPrompt_containsSafetyRulesAndConfiguredRating() {
        String prompt = provider.getSystemPrompt();

        assertTrue(prompt.contains("booking assistant") || prompt.contains("hotel room search assistant"));
        assertTrue(prompt.contains("Never generate SQL"));
        assertTrue(prompt.contains("minAvgRating=4.0"));
        assertTrue(prompt.contains("auto language mode"));
        assertTrue(prompt.contains("Սևանի մոտ տուն գտիր"));
        assertTrue(prompt.contains("do NOT guess roomType"));
        assertTrue(prompt.contains("apartmentRooms"));
        assertTrue(prompt.contains("однокомнатную квартиру"));
        assertTrue(prompt.contains("Never access or mention another user's data"));
    }

    @Test
    void getSystemPrompt_usesConfiguredDefaultRating() {
        aiProperties.setDefaultMinAvgRating(3.5);

        String prompt = provider.getSystemPrompt();

        assertTrue(prompt.contains("minAvgRating=3.5"));
    }

    @Test
    void getSystemPrompt_includesAuthoritativeTodayAndOctoberResolution() {
        String prompt = provider.getSystemPrompt();

        assertTrue(prompt.contains("ISO: 2026-09-02"));
        assertTrue(prompt.contains("2 September 2026"));
        assertTrue(prompt.contains("search_available_rooms"));
        assertTrue(prompt.contains("2026-10-10"));
        assertTrue(prompt.contains("2026-10-15"));
        assertTrue(prompt.contains("2026"));
        assertTrue(prompt.contains("YYYY-MM-DD"));
        assertTrue(prompt.contains("[Open room](/room-details-book/{id})"));
    }

    @Test
    void getSystemPrompt_includesAgentClarifyBudgetAndGuestsRules() {
        String prompt = provider.getSystemPrompt();

        assertTrue(prompt.contains("Clarify-first"));
        assertTrue(prompt.contains("totalBudget"));
        assertTrue(prompt.contains("minMaxAdults"));
        assertTrue(prompt.contains("Do NOT invent dates"));
        assertTrue(prompt.contains("Continue the previous request"));
        assertTrue(prompt.contains("nearCity"));
        assertTrue(prompt.contains("2026-11-15"));
        assertTrue(prompt.contains("do NOT ask for dates again")
                || prompt.contains("Do NOT ask for dates again"));
    }

    @Test
    void getSystemPrompt_mapsDomToPropertyKindHouseNotRoomType() {
        String prompt = provider.getSystemPrompt();

        assertTrue(prompt.contains("propertyKind"));
        assertTrue(prompt.contains("Найди дом рядом с Севаном"));
        assertTrue(prompt.contains("search_rooms(nearCity=Sevan, propertyKind=HOUSE)"));
        assertTrue(prompt.contains("Do NOT set roomType=House"));
        assertTrue(prompt.contains("дом") && prompt.contains("propertyKind=HOUSE"));
    }
}
