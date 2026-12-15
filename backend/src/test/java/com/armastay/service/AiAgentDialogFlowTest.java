package com.armastay.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.config.AiProperties;
import com.armastay.ai.converter.LlmMessageConverter;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.ai.tools.AiTool;
import com.armastay.ai.tools.AiToolArgumentParser;
import com.armastay.ai.tools.AiToolExecutor;
import com.armastay.ai.tools.AiToolRegistry;
import com.armastay.ai.tools.AiToolResult;
import com.armastay.ai.tools.AiToolSchemaProvider;
import com.armastay.ai.tools.DirectSearchFastPath;
import com.armastay.config.ChatRateLimitProperties;
import com.armastay.config.LlmConcurrencyLimiter;
import com.armastay.dto.Response;
import com.armastay.entity.ChatMessage;
import com.armastay.entity.ChatMessageRole;
import com.armastay.entity.Conversation;
import com.armastay.entity.User;
import com.armastay.repository.ConversationRepository;
import com.armastay.service.chat.ChatMessageValidator;
import com.armastay.service.implementations.AiAgentService;
import com.armastay.service.interfaces.IConversationService;
import com.armastay.service.search.ConversationSearchStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Multi-turn chats through the real fast path, the real saved search state and the real tool
 * executor. Only the database search and the LLM are fakes; the LLM must not be needed here.
 */
class AiAgentDialogFlowTest {

    private static final String EMAIL = "guest@example.com";
    private static final Long CONVERSATION_ID = 10L;

    private final List<Map<String, Object>> searchCalls = new ArrayList<>();
    private final List<ChatMessage> history = new ArrayList<>();
    private LlmClient llmClient;
    private AiAgentService agent;
    /** The fake search finds nothing while this aspect is required. */
    private String relaxationFor;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        AiToolExecutor executor = new AiToolExecutor(
                new AiToolRegistry(List.of(new FakeSearch(), new FakeDatedSearch())),
                new AiToolArgumentParser(objectMapper),
                objectMapper);
        ZoneId zone = ZoneId.of("Asia/Yerevan");
        Clock clock = Clock.fixed(LocalDate.of(2026, 9, 2).atStartOfDay(zone).toInstant(), zone);
        DirectSearchFastPath fastPath = new DirectSearchFastPath(
                new CityAliasResolver(), new StayDateRangeResolver(clock), executor, objectMapper);

        User user = new User();
        user.setId(1L);
        user.setEmail(EMAIL);
        Conversation conversation = new Conversation();
        conversation.setId(CONVERSATION_ID);
        conversation.setUser(user);
        conversation.setCreatedAt(LocalDateTime.now());
        conversation.setUpdatedAt(LocalDateTime.now());

        ConversationRepository conversations = mock(ConversationRepository.class);
        when(conversations.findById(CONVERSATION_ID)).thenReturn(Optional.of(conversation));
        when(conversations.saveAndFlush(any(Conversation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        IConversationService conversationService = mock(IConversationService.class);
        when(conversationService.requireOwnedConversation(EMAIL, CONVERSATION_ID)).thenReturn(conversation);
        when(conversationService.getRecentMessagesForContext(any(), anyInt()))
                .thenAnswer(invocation -> new ArrayList<>(history));
        when(conversationService.addMessage(anyString(), any(), any(), any(), any())).thenAnswer(invocation -> {
            ChatMessage message = new ChatMessage();
            message.setConversation(conversation);
            message.setRole(invocation.getArgument(2));
            // Same rule as the real ConversationService: an empty message is rejected.
            message.setContent(new ChatMessageValidator().validateAndNormalizeContent(invocation.getArgument(3)));
            message.setToolName(invocation.getArgument(4));
            message.setCreatedAt(LocalDateTime.now());
            history.add(message);
            return message;
        });

        llmClient = mock(LlmClient.class);
        AiProperties aiProperties = new AiProperties();
        aiProperties.getOpenai().setApiKey("test-key");
        ChatRateLimitProperties limits = new ChatRateLimitProperties();
        limits.setMaxConcurrentLlmCalls(5);

        agent = new AiAgentService();
        ReflectionTestUtils.setField(agent, "conversationService", conversationService);
        ReflectionTestUtils.setField(agent, "chatMessageValidator", new ChatMessageValidator());
        ReflectionTestUtils.setField(agent, "llmMessageConverter", mock(LlmMessageConverter.class));
        ReflectionTestUtils.setField(agent, "llmClient", llmClient);
        ReflectionTestUtils.setField(agent, "aiToolSchemaProvider", mock(AiToolSchemaProvider.class));
        ReflectionTestUtils.setField(agent, "aiToolExecutor", executor);
        ReflectionTestUtils.setField(agent, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(agent, "llmConcurrencyLimiter", new LlmConcurrencyLimiter(limits));
        ReflectionTestUtils.setField(agent, "directSearchFastPath", fastPath);
        ReflectionTestUtils.setField(agent, "conversationSearchStateService",
                new ConversationSearchStateService(objectMapper, conversations));
        ReflectionTestUtils.setField(agent, "objectMapper", objectMapper);
    }

    @Test
    void newSearchInAnotherCity_isNotTreatedAsNextPageOfTheOldOne() {
        String first = say("Найди отель в Ереване");
        assertTrue(first.contains("Yerevan Hotel 1"));

        String second = say("Найди дом в Гюмри");

        assertEquals(2, searchCalls.size(), "the second message must run its own search");
        assertEquals("Gyumri", searchCalls.get(1).get("city"));
        assertEquals("HOUSE", searchCalls.get(1).get("propertyKind"));
        assertTrue(second.contains("Gyumri Hotel 1"));
        assertFalse(second.contains("Yerevan Hotel 4"));
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void more_pagesThroughSavedResultsWithoutAnotherSearch() {
        say("Найди отель в Ереване");

        String more = say("Покажи ещё");

        assertEquals(1, searchCalls.size());
        assertTrue(more.contains("Yerevan Hotel 4"));
        assertFalse(more.contains("Yerevan Hotel 1"));
    }

    @Test
    void maxPriceAndRoomType_reachTheSearch() {
        say("Find Deluxe in Yerevan under 200");

        Map<String, Object> call = searchCalls.get(0);
        assertEquals("Yerevan", call.get("city"));
        assertEquals("Deluxe", call.get("roomType"));
        assertEquals(200.0, ((Number) call.get("maxRoomPrice")).doubleValue());
        assertEquals("LT", call.get("maxPriceOperator"));
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void cityFollowUp_keepsThePriceFromTheSavedSearch() {
        say("Найди квартиру в Ереване до 50 долларов");

        say("а в Гюмри?");

        Map<String, Object> followUp = searchCalls.get(1);
        assertEquals("Gyumri", followUp.get("city"));
        assertEquals(50.0, ((Number) followUp.get("maxRoomPrice")).doubleValue());
        assertEquals("LTE", followUp.get("maxPriceOperator"));
        assertNull(followUp.get("results"), "saved cards are bookkeeping, not search arguments");
    }

    @Test
    void freshSearch_dropsFiltersOfTheEarlierOne() {
        say("Find Deluxe in Yerevan under 200");

        say("Найди дом в Дилижане");

        Map<String, Object> second = searchCalls.get(1);
        assertEquals("Dilijan", second.get("city"));
        assertNull(second.get("roomType"));
        assertNull(second.get("maxRoomPrice"));
    }

    @Test
    void amenitiesInTheFirstMessageReachTheSearchAndTheReplySaysThem() {
        String reply = say("Найди квартиру в Ереване с кондиционером и парковкой");

        assertEquals(List.of("AIR_CONDITIONING", "PARKING"), searchCalls.get(0).get("amenities"));
        assertEquals("Yerevan", searchCalls.get(0).get("city"));
        assertTrue(reply.startsWith("С удобствами: Кондиционер, Парковка."), reply);
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void amenityFollowUpsAddAndRemoveConditionsAndKeepTheRest() {
        say("Найди квартиру в Ереване до 50 долларов");

        say("а с парковкой?");
        Map<String, Object> withParking = searchCalls.get(1);
        assertEquals(List.of("PARKING"), withParking.get("amenities"));
        assertEquals("Yerevan", withParking.get("city"), "the place stays");
        assertEquals(50.0, ((Number) withParking.get("maxRoomPrice")).doubleValue(), "the price stays");

        say("и с Wi-Fi");
        assertEquals(List.of("PARKING", "WIFI"), searchCalls.get(2).get("amenities"));

        String removed = say("убери условие про парковку");
        assertEquals(List.of("WIFI"), searchCalls.get(3).get("amenities"));
        assertTrue(removed.startsWith("С удобствами: Wi-Fi."), removed);

        String none = say("без Wi-Fi тоже можно");
        assertNull(searchCalls.get(4).get("amenities"));
        assertEquals("Yerevan", searchCalls.get(4).get("city"));
        assertTrue(none.startsWith("Условия по удобствам сняты."), none);
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void armenianAmenityFollowUp() {
        say("Գտիր բնակարան Երևանում");

        String reply = say("իսկ կայանատեղիով");

        assertEquals(List.of("PARKING"), searchCalls.get(1).get("amenities"));
        assertTrue(reply.startsWith("Հարմարություններով՝ Կայանատեղի։"), reply);
    }

    @Test
    void wishesReachTheSearchAndCanBeDroppedOneByOne() {
        String reply = say("Найди тихую квартиру в Ереване, чтобы не переплатить, с защитой");
        Map<String, Object> first = searchCalls.get(0);
        assertEquals(List.of("NOISE"), first.get("confirmedAspects"));
        assertEquals(true, first.get("fairPriceOnly"));
        assertEquals(true, first.get("eventProtection"));
        assertTrue(reply.startsWith("Условия: «Тишина / шум» — подтверждено гостями; только обычная цена (🟢); защита событием (🛡)."), reply);

        String removed = say("убери условие про тишину");
        Map<String, Object> second = searchCalls.get(1);
        assertNull(second.get("confirmedAspects"));
        assertEquals(true, second.get("fairPriceOnly"), "the other conditions stay");
        assertEquals("Yerevan", second.get("city"));
        assertTrue(removed.startsWith("Условия: только обычная цена"), removed);

        say("а теперь ещё чистую");
        assertEquals(List.of("CLEANLINESS"), searchCalls.get(2).get("confirmedAspects"));

        say("убери условие про честную цену");
        assertNull(searchCalls.get(3).get("fairPriceOnly"));
        say("убери защиту");
        assertNull(searchCalls.get(4).get("eventProtection"));
        String last = say("чистота не важна");
        assertNull(searchCalls.get(5).get("confirmedAspects"));
        assertTrue(last.startsWith("Условие снято, проверенных условий больше нет."), last);
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void yesToTheOfferDropsOnlyTheNamedCondition() {
        relaxationFor = "NOISE";
        String empty = say("Найди тихую и чистую квартиру в Ереване с защитой");
        assertTrue(empty.contains("Мешает условие «Тишина / шум — подтверждено гостями»: без него вариантов — 5."), empty);

        String shown = say("да");
        Map<String, Object> second = searchCalls.get(1);
        assertEquals(List.of("CLEANLINESS"), second.get("confirmedAspects"));
        assertEquals(true, second.get("eventProtection"));
        assertEquals("Yerevan", second.get("city"));
        assertNull(second.get("offer"), "bookkeeping never reaches the tool");
        assertTrue(shown.startsWith("Условия: «Чистота»"), shown);
        assertTrue(shown.contains("Yerevan Hotel 1") && shown.contains("в городе Ереван"), shown);

        say("а в Гюмри?");
        int calls = searchCalls.size();
        assertEquals("Gyumri", searchCalls.get(calls - 1).get("city"));
    }

    @Test
    void noPlace_oneQuestionAndTheAnswerJoinsTheConditions() {
        String question = say("Найди тихую квартиру с парковкой до 50 долларов");
        assertEquals("В каком городе или рядом с каким событием искать?", question);
        assertTrue(searchCalls.isEmpty(), "nothing is searched before the answer");

        String reply = say("Гюмри");
        Map<String, Object> call = searchCalls.get(0);
        assertEquals("Gyumri", call.get("city"));
        assertEquals(List.of("NOISE"), call.get("confirmedAspects"));
        assertEquals(List.of("PARKING"), call.get("amenities"));
        assertEquals(50.0, ((Number) call.get("maxRoomPrice")).doubleValue());
        assertNull(call.get("pendingQuestion"), "bookkeeping never reaches the tool");
        assertTrue(reply.contains("Gyumri Hotel 1"), reply);

        say("а в Ереване?");
        assertEquals("Yerevan", searchCalls.get(1).get("city"), "the question is closed, follow-ups work as before");
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void vagueDates_areAskedAfterThePlaceOneQuestionAtATime() {
        assertEquals("Which town, or near which event, should I search?", say("Find a quiet flat in December"));
        assertEquals("Please give the dates: check-in and check-out, for example “10–12 December”.", say("Yerevan please"));
        assertEquals("Please give the dates: check-in and check-out, for example “10–12 December”.", say("in December"));
        assertTrue(searchCalls.isEmpty());

        say("any dates are fine");
        assertEquals("Yerevan", searchCalls.get(0).get("city"));
        assertEquals(List.of("NOISE"), searchCalls.get(0).get("confirmedAspects"));
    }

    @Test
    void armenianQuestionAndAnywhere() {
        assertEquals("Ո՞ր քաղաքում կամ ո՞ր միջոցառման մոտ փնտրեմ։", say("Գտիր հանգիստ բնակարան"));
        say("ցանկացած");
        assertNull(searchCalls.get(0).get("city"));
        assertEquals(List.of("NOISE"), searchCalls.get(0).get("confirmedAspects"));
    }

    @Test
    void aNewFullRequestDropsTheQuestion() {
        say("Найди тихую квартиру");
        say("Найди отель в Дилижане");
        assertEquals("Dilijan", searchCalls.get(0).get("city"));
        assertNull(searchCalls.get(0).get("confirmedAspects"), "the new request does not inherit the unfinished one");
    }

    @Test
    void anEventAnswersTheQuestionAndKeepsTheConditions() {
        com.armastay.ai.tools.EventChatResponder events = mock(com.armastay.ai.tools.EventChatResponder.class);
        com.armastay.entity.Event concert = new com.armastay.entity.Event();
        concert.setId(7L);
        concert.setStartsOn(LocalDate.of(2026, 10, 3));
        concert.setEndsOn(LocalDate.of(2026, 10, 3));
        when(events.eventsNamed("концерт Меладзе")).thenReturn(List.of(concert));
        ReflectionTestUtils.setField(agent, "eventChatResponder", events);

        say("Найди тихую квартиру");
        say("концерт Меладзе");

        Map<String, Object> call = searchCalls.get(0);
        assertEquals(7, ((Number) call.get("nearEventId")).intValue());
        assertEquals("2026-10-03", call.get("checkInDate"));
        assertEquals("2026-10-04", call.get("checkOutDate"));
        assertEquals(List.of("NOISE"), call.get("confirmedAspects"));
    }

    @Test
    void executableRequestsAreNotQuestioned() {
        for (String text : List.of("Найди тихую квартиру в Ереване", "Найди дом где угодно в Армении",
                "Find a flat in Yerevan for 10-12 December", "Найди домик в Дилижане на выходные")) {
            int before = searchCalls.size();
            String reply = say(text);
            assertEquals(before + 1, searchCalls.size(), text + " -> " + reply);
        }
    }

    @Test
    void hybrid_aRefinementWithoutAPlaceKeepsTheSavedPlace() {
        com.armastay.ai.intent.SearchIntentExtractor extractor = intentExtractor("hybrid");
        when(extractor.extract(anyString())).thenReturn(java.util.Optional.empty());
        say("Найди дом в Севане");
        when(extractor.extract("Только до 60 долларов")).thenReturn(java.util.Optional.of(new com.armastay.ai.intent.SearchIntent(
                "RU", null, null, null, null, null, null, null, null, null, null, null, 60.0, null, null,
                false, false, java.util.Set.of())));

        say("Только до 60 долларов");

        Map<String, Object> refined = searchCalls.get(1);
        assertEquals("Sevan", refined.get("city"));
        assertEquals("HOUSE", refined.get("propertyKind"));
        assertEquals(60.0, ((Number) refined.get("maxRoomPrice")).doubleValue());
    }

    @Test
    void hybrid_anIntentWithoutAPlaceIsAskedAbout() {
        com.armastay.ai.intent.SearchIntentExtractor extractor = intentExtractor("structured");
        when(extractor.extract(anyString())).thenReturn(java.util.Optional.of(new com.armastay.ai.intent.SearchIntent(
                "RU", null, null, null, null, null, null, 2, null, null, "HOUSE", null, null, null, null,
                false, false, java.util.Set.of())));
        assertEquals("В каком городе или рядом с каким событием искать?", say("нам бы домик на двоих"));
        assertTrue(searchCalls.isEmpty());

        say("Севан");
        assertEquals("Sevan", searchCalls.get(0).get("city"));
        assertEquals("HOUSE", searchCalls.get(0).get("propertyKind"));
        assertEquals(2, ((Number) searchCalls.get(0).get("minMaxAdults")).intValue());
    }

    @Test
    void favoritesAnswerKeepsTheSavedSearchAndTheUserIsKnownOnlyDuringTheTurn() {
        com.armastay.favorites.FavoritesChatResponder favorites =
                mock(com.armastay.favorites.FavoritesChatResponder.class);
        ReflectionTestUtils.setField(agent, "favoritesChatResponder", favorites);
        List<String> seen = new ArrayList<>();
        when(favorites.looksLikeFavorites("покажи моё избранное")).thenReturn(true);
        when(favorites.answer("покажи моё избранное")).thenAnswer(call -> {
            seen.add(com.armastay.ai.tools.ChatUserContext.email().orElse(null));
            return Optional.of(new DirectSearchFastPath.FastSearchAnswer(
                    AiToolNames.LIST_MY_FAVORITES, "{\"success\":true}", "Ваше избранное (1):", null));
        });
        say("Найди дом в Дилижане");

        assertEquals("Ваше избранное (1):", say("покажи моё избранное"));
        assertEquals(List.of(EMAIL), seen);
        assertTrue(com.armastay.ai.tools.ChatUserContext.email().isEmpty(), "nothing stays on the thread");
        assertEquals(1, searchCalls.size(), "not a room search");

        say("а в Гюмри?");
        assertEquals("HOUSE", searchCalls.get(1).get("propertyKind"), "the earlier search can be continued");
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void wishesInArmenianAndEnglish() {
        say("Գտիր հանգիստ բնակարան Երևանում, որ չգերավճարեմ");
        assertEquals(List.of("NOISE"), searchCalls.get(0).get("confirmedAspects"));
        assertEquals(true, searchCalls.get(0).get("fairPriceOnly"));

        say("Find a quiet flat in Gyumri with protection");
        assertEquals(List.of("NOISE"), searchCalls.get(1).get("confirmedAspects"));
        assertEquals(true, searchCalls.get(1).get("eventProtection"));
        assertNull(searchCalls.get(1).get("fairPriceOnly"), "a new search does not inherit old wishes");
    }

    @Test
    void conciergeOffKeepsTheOldChat() {
        ReflectionTestUtils.setField(ReflectionTestUtils.getField(agent, "directSearchFastPath"), "conciergeEnabled", false);
        String reply = say("Найди тихую квартиру в Ереване, чтобы не переплатить");
        assertNull(searchCalls.get(0).get("confirmedAspects"));
        assertNull(searchCalls.get(0).get("fairPriceOnly"));
        assertFalse(reply.startsWith("Условия"), reply);
    }

    private String say(String text) {
        Response response = agent.processUserMessage(EMAIL, CONVERSATION_ID, text);
        assertEquals(200, response.getStatusCode(), response.getMessage());
        return response.getChatMessage().getContent();
    }

    /** Returns five rooms in whatever city was asked for and records the arguments it got. */
    private class FakeSearch implements AiTool {
        @Override
        public String getName() {
            return AiToolNames.SEARCH_ROOMS;
        }

        @Override
        public AiToolResult execute(Map<String, Object> arguments) {
            searchCalls.add(new LinkedHashMap<>(arguments));
            String city = String.valueOf(arguments.getOrDefault("city", "Armenia"));
            if (relaxationFor != null && String.valueOf(arguments.get("confirmedAspects")).contains(relaxationFor)) {
                return AiToolResult.success(getName(), "successful", Map.of("rooms", List.of(), "count", 0, "totalCount", 0,
                        "relaxation", Map.of("field", "confirmedAspects", "value", relaxationFor, "count", 5)));
            }
            List<Map<String, Object>> rooms = new ArrayList<>();
            for (int index = 1; index <= 5; index++) {
                Map<String, Object> room = new LinkedHashMap<>();
                room.put("id", index);
                room.put("hotelName", city + " Hotel " + index);
                room.put("city", city);
                room.put("roomPrice", 40 + index);
                room.put("pagePath", "/room-details-book/" + index);
                rooms.add(room);
            }
            return AiToolResult.success(getName(), "successful", Map.of("rooms", rooms, "count", 5, "totalCount", 5));
        }
    }

    /** The same fake under the name of the dated search. */
    private class FakeDatedSearch extends FakeSearch {
        @Override
        public String getName() {
            return AiToolNames.SEARCH_AVAILABLE_ROOMS;
        }
    }

    private com.armastay.ai.intent.SearchIntentExtractor intentExtractor(String mode) {
        com.armastay.ai.intent.SearchIntentExtractor extractor =
                mock(com.armastay.ai.intent.SearchIntentExtractor.class);
        ReflectionTestUtils.setField(agent, "searchIntentExtractor", extractor);
        ((AiProperties) ReflectionTestUtils.getField(agent, "aiProperties")).getIntent().setMode(mode);
        return extractor;
    }

    @Test
    void aRouteAnswerWithoutToolJsonReachesTheGuest() {
        com.armastay.routes.RouteChatResponder routes = mock(com.armastay.routes.RouteChatResponder.class);
        ReflectionTestUtils.setField(agent, "routeChatResponder", routes);
        when(routes.looksLikeRoute(anyString())).thenReturn(true);
        when(routes.answer(anyString())).thenReturn(Optional.of(new DirectSearchFastPath.FastSearchAnswer(
                "plan_route", null, "Маршрут Ереван 2 → Дилижан 2. [Открыть маршрут на карте](/route?legs=Yerevan:2,Dilijan:2)", null)));

        String reply = say("Ереван 2 ночи, потом Дилижан 2");

        assertTrue(reply.contains("(/route?legs=Yerevan:2,Dilijan:2)"), reply);
        assertTrue(searchCalls.isEmpty(), "a route is planned, not searched");
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void hybrid_providerDownFallsBackToTheRegexSearch() {
        com.armastay.ai.intent.SearchIntentExtractor extractor = intentExtractor("hybrid");
        when(extractor.extract(anyString())).thenReturn(java.util.Optional.empty());

        String reply = say("Найди отель в Ереване");

        assertEquals("Yerevan", searchCalls.get(0).get("city"));
        assertTrue(reply.contains("Yerevan Hotel 1"));
    }

    @Test
    void structured_theExtractedIntentDrivesTheSearch() {
        com.armastay.ai.intent.SearchIntentExtractor extractor = intentExtractor("structured");
        when(extractor.extract(anyString())).thenReturn(java.util.Optional.of(new com.armastay.ai.intent.SearchIntent(
                "RU", "Gyumri", null, null, null, null, null, 2, null, null, "HOUSE", null, 80.0, null, null,
                false, false, java.util.Set.of())));

        say("хочу домик в гюмриии до 80 баксов на двоих");

        Map<String, Object> call = searchCalls.get(0);
        assertEquals("Gyumri", call.get("city"));
        assertEquals("HOUSE", call.get("propertyKind"));
        assertEquals(80.0, ((Number) call.get("maxRoomPrice")).doubleValue());
        assertEquals(2, ((Number) call.get("minMaxAdults")).intValue());
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }

    @Test
    void hybrid_moreStillPagesSavedResultsWithoutExtraction() {
        com.armastay.ai.intent.SearchIntentExtractor extractor = intentExtractor("hybrid");
        when(extractor.extract(anyString())).thenReturn(java.util.Optional.empty());
        say("Найди отель в Ереване");

        String more = say("Покажи ещё");

        assertEquals(1, searchCalls.size());
        assertTrue(more.contains("Yerevan Hotel 4"));
        verify(extractor, org.mockito.Mockito.times(1)).extract(anyString());
    }
}
