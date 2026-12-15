package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.StayDateRangeResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DirectSearchFastPathTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");

    private AiToolExecutor aiToolExecutor;
    private DirectSearchFastPath fastPath;

    @BeforeEach
    void setUp() {
        aiToolExecutor = mock(AiToolExecutor.class);
        Clock clock = Clock.fixed(LocalDate.of(2026, 9, 2).atStartOfDay(ZONE).toInstant(), ZONE);
        fastPath = new DirectSearchFastPath(
                new CityAliasResolver(),
                new StayDateRangeResolver(clock),
                aiToolExecutor,
                new ObjectMapper()
        );
    }

    @Test
    void houseNearSevan_skipsModelAndReturnsRoomLink() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":7,"hotelName":"Lake House","roomPrice":80,"pagePath":"/room-details-book/7"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch("Найди дом рядом с Севаном");

        assertTrue(answer.isPresent());
        assertEquals(AiToolNames.SEARCH_ROOMS, answer.get().toolName());
        assertTrue(answer.get().reply().contains("Lake House"));
        assertTrue(answer.get().reply().contains("/room-details-book/7"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"nearCity\":\"Sevan\""));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"propertyKind\":\"HOUSE\""));
    }

    @Test
    void datedSevanSearch_usesAvailabilityTool() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_AVAILABLE_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch(
                "Find a room near Sevan available november 15-november 30"
        );

        assertTrue(answer.isPresent());
        assertEquals(AiToolNames.SEARCH_AVAILABLE_ROOMS, answer.get().toolName());
        assertTrue(answer.get().reply().toLowerCase().contains("nothing"));
        verify(aiToolExecutor).executeAsJson(
                eq(AiToolNames.SEARCH_AVAILABLE_ROOMS),
                contains("\"checkInDate\":\"2026-11-15\"")
        );
    }

    @Test
    void greetingWithoutCity_staysOnModelPath() {
        assertTrue(fastPath.trySearch("привет").isEmpty());
        assertTrue(fastPath.trySearch("я из Еревана").isEmpty());
        assertTrue(fastPath.trySearch("двушка").isEmpty());
    }

    @Test
    void russianTwoRoomSlangInSevan_searchesWithoutModel() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":4,"hotelName":"Sevan Flat","roomPrice":55,"pagePath":"/room-details-book/4"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch("двушка в севане");

        assertTrue(answer.isPresent());
        assertEquals(AiToolNames.SEARCH_ROOMS, answer.get().toolName());
        assertTrue(answer.get().reply().contains("двухкомнатных"));
        assertTrue(answer.get().reply().contains("Севан"));
        assertTrue(answer.get().reply().contains("Открыть"));
        assertTrue(answer.get().reply().contains("/room-details-book/4"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"city\":\"Sevan\""));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"apartmentRooms\":2"));
    }

    @Test
    void armenianTwoRoomInSevan_repliesInArmenian() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":9,"hotelName":"Lake Flat","roomPrice":60,"pagePath":"/room-details-book/9"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch("երկսենյականոց Սևանում");

        assertTrue(answer.isPresent());
        assertTrue(answer.get().reply().contains("երկսենյականոց"));
        assertTrue(answer.get().reply().contains("Սևան"));
        assertTrue(answer.get().reply().contains("Բացել"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"city\":\"Sevan\""));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"apartmentRooms\":2"));
    }

    @Test
    void twoRoomsAnywhereInArmenia_searchesWithoutACity() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":3,"hotelName":"Center Flat","roomPrice":40,"pagePath":"/room-details-book/3"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch("хочу двушку в Армении");

        assertTrue(answer.isPresent());
        assertTrue(answer.get().reply().contains("двухкомнатных"));
        assertTrue(answer.get().reply().contains("Армении"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"apartmentRooms\":2"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), org.mockito.ArgumentMatchers.argThat(
                json -> !json.contains("\"city\"")
        ));
    }

    @Test
    void eitherYerevanOrGyumri_searchesBothCities() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":8,"hotelName":"City Stay","roomPrice":70,"pagePath":"/room-details-book/8"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch("в Ереване либо в Гюмри найди");

        assertTrue(answer.isPresent());
        assertTrue(answer.get().reply().contains("Ереван"));
        assertTrue(answer.get().reply().contains("Гюмри"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"cityIn\":[\"Yerevan\",\"Gyumri\"]"));
    }

    @Test
    void fourStarsInYerevan_filtersByReviewScore() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":2,"hotelName":"High Score","roomPrice":90,"pagePath":"/room-details-book/2"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch("четыре звезды в ереване");

        assertTrue(answer.isPresent());
        assertTrue(answer.get().reply().contains("от 4"));
        assertTrue(answer.get().reply().contains("Ереван"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"city\":\"Yerevan\""));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"minAvgRating\":4"));
    }

    @Test
    void ratingFromFourWithoutStars_usesInclusiveMinimum() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn(
                "{\"success\":true,\"data\":{\"totalCount\":1,\"rooms\":[]}}");

        Optional<DirectSearchFastPath.FastSearchAnswer> answer =
                fastPath.trySearch("дом в Севане с рейтингом от 4");

        assertTrue(answer.isPresent());
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS),
                org.mockito.ArgumentMatchers.argThat((String json) ->
                        json.contains("\"minAvgRating\":4.0")
                                && json.contains("\"propertyKind\":\"HOUSE\"")
                                && !json.contains("\"ratingOperator\":\"GT\"")));
    }

    @Test
    void wordAndHalfRating_isParsedAsFourAndHalf() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn(
                "{\"success\":true,\"data\":{\"rooms\":[]}}");

        assertTrue(fastPath.trySearch("отель в Севане с оценкой от четырёх с половиной").isPresent());
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS),
                contains("\"minAvgRating\":4.5"));
    }

    @Test
    void invalidRatingDoesNotCallSearch() {
        assertTrue(fastPath.trySearch("дом в Севане с рейтингом 5.5").isEmpty());
        verifyNoInteractions(aiToolExecutor);
    }

    @Test
    void russianRatingAboveThree_usesStrictRatingOperator() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch(
                "Найди мне квартиру в Ереване с рейтингом выше 3"
        );

        assertTrue(answer.isPresent());
        verify(aiToolExecutor).executeAsJson(
                eq(AiToolNames.SEARCH_ROOMS),
                contains("\"minAvgRating\":3")
        );
        verify(aiToolExecutor).executeAsJson(
                eq(AiToolNames.SEARCH_ROOMS),
                contains("\"ratingOperator\":\"GT\"")
        );
    }

    @Test
    void armenianFourStars_repliesInArmenian() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":6,"hotelName":"Ankyun","roomPrice":75,"pagePath":"/room-details-book/6"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch("չորս աստղ Երևանում");

        assertTrue(answer.isPresent());
        assertTrue(answer.get().reply().contains("4 աստղ"));
        assertTrue(answer.get().reply().contains("Երևան"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"minAvgRating\":4"));
    }

    @Test
    void armenianRatingAboveThree_usesStrictRatingOperator() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch(
                "Գտիր ինձ համար 3-ից բարձր վարկանիշ ունեցող բնակարան Սևանում"
        );

        assertTrue(answer.isPresent());
        verify(aiToolExecutor).executeAsJson(
                eq(AiToolNames.SEARCH_ROOMS),
                contains("\"city\":\"Sevan\"")
        );
        verify(aiToolExecutor).executeAsJson(
                eq(AiToolNames.SEARCH_ROOMS),
                contains("\"minAvgRating\":3")
        );
        verify(aiToolExecutor).executeAsJson(
                eq(AiToolNames.SEARCH_ROOMS),
                contains("\"ratingOperator\":\"GT\"")
        );
    }

    @Test
    void threePlusStars_filtersFromThreeUsingRealScores() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":5,"hotelName":"Score House","roomPrice":60,"avgRating":4.2,"reviewCount":3,"pagePath":"/room-details-book/5"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch(
                "найди отель в Ереване три плюс звёзд"
        );

        assertTrue(answer.isPresent());
        assertTrue(answer.get().reply().contains("от 3"));
        assertTrue(answer.get().reply().contains("4.2"));
        assertTrue(answer.get().reply().contains("3 отз."));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"minAvgRating\":3"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"sortBy\":\"AVG_RATING\""));
    }

    @Test
    void digitPlusAndRange_useTheLowerScore() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[]}}
                """);

        assertTrue(fastPath.trySearch("3+ stars in Yerevan").isPresent());
        assertTrue(fastPath.trySearch("от трёх до пяти звёзд в Ереване").isPresent());
        verify(aiToolExecutor, times(2)).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"minAvgRating\":3"));
        verify(aiToolExecutor, org.mockito.Mockito.never()).executeAsJson(
                eq(AiToolNames.SEARCH_ROOMS),
                contains("\"minAvgRating\":5")
        );
    }

    @Test
    void cityFollowUp_keepsThreeStarHotelFilter() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"totalCount":6,"rooms":[{"id":5,"hotelName":"Score House","roomPrice":60,"avgRating":4.2,"reviewCount":3,"pagePath":"/room-details-book/5"}]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.tryCityFollowUp(
                "իսկ երևանում՞",
                "3 աստղանի կամ բարձր հյուրանոց սևանում"
        );

        assertTrue(answer.isPresent());
        assertTrue(answer.get().reply().contains("Երևան"));
        assertTrue(answer.get().reply().contains("3 աստղ"));
        assertTrue(answer.get().reply().contains("ընդամենը 6"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"city\":\"Yerevan\""));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"minAvgRating\":3"));
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"propertyKind\":\"HOTEL\""));
        verify(aiToolExecutor, org.mockito.Mockito.never()).executeAsJson(
                eq(AiToolNames.SEARCH_ROOMS),
                contains("Sevan")
        );
    }

    @Test
    void countQuestion_usesTheRealTotal() {
        Optional<String> reply = fastPath.countReply(
                "քանի տարբերակ կա",
                "{\"success\":true,\"data\":{\"totalCount\":8,\"count\":3,\"rooms\":[{},{},{}]}}"
        );

        assertTrue(reply.isPresent());
        assertTrue(reply.get().contains("8"));
        assertTrue(reply.get().contains("3"));
        assertTrue(fastPath.trySearch("քանի տարբերակ կա").isEmpty());
    }

    @Test
    void initialReplyShowsOnlyFirstThreeAndOffersRemainingResults() {
        Optional<String> answer = fastPath.formatToolRooms(
                "Найди жильё в Ереване",
                """
                {"success":true,"data":{"totalCount":6,"rooms":[
                  {"id":1,"hotelName":"One","pagePath":"/room-details-book/1"},
                  {"id":2,"hotelName":"Two","pagePath":"/room-details-book/2"},
                  {"id":3,"hotelName":"Three","pagePath":"/room-details-book/3"},
                  {"id":4,"hotelName":"Four","pagePath":"/room-details-book/4"},
                  {"id":5,"hotelName":"Five","pagePath":"/room-details-book/5"},
                  {"id":6,"hotelName":"Six","pagePath":"/room-details-book/6"}
                ]}}
                """
        );

        assertTrue(answer.isPresent());
        assertTrue(answer.get().contains("3 из 6"));
        assertTrue(answer.get().contains("One"));
        assertTrue(answer.get().contains("Three"));
        assertFalse(answer.get().contains("Four"));
        assertTrue(answer.get().contains("ещё"));
    }

    @Test
    void starsWithoutANumber_stayOnTheModelPath() {
        assertFalse(fastPath.trySearch("найди отель в Ереване со звёздами").isPresent());
        verifyNoInteractions(aiToolExecutor);
    }

    @Test
    void formatToolRooms_includesRealRoomDetailsWithoutInventingCity() {
        Optional<String> answer = fastPath.formatToolRooms(
                "Найди двухкомнатную квартиру до 30 долларов",
                """
                {"success":true,"data":{"rooms":[{
                  "hotelName":"Gyumri Garden House",
                  "city":"Gyumri",
                  "marz":"Shirak",
                  "address":"Abovyan 10",
                  "apartmentRooms":2,
                  "roomPrice":17.5,
                  "avgRating":4.3,
                  "reviewCount":6,
                  "roomDescription":"Bright apartment near the center",
                  "pagePath":"/room-details-book/12"
                }]}}
                """
        );

        assertTrue(answer.isPresent());
        String text = answer.get();
        assertTrue(text.contains("Gyumri"));
        assertTrue(text.contains("Shirak"));
        assertTrue(text.contains("Abovyan 10"));
        assertTrue(text.contains("2"));
        assertTrue(text.contains("17.5 USD"));
        assertTrue(text.contains("4.3"));
        assertTrue(text.contains("6"));
        assertTrue(text.contains("Bright apartment near the center"));
        assertTrue(text.contains("[Открыть](/room-details-book/12)"));
        assertFalse(text.contains("в Армении"));
    }

    @Test
    void formatToolRooms_marksMissingRatingWhenNoFilterIsActive() {
        Optional<String> answer = fastPath.formatToolRooms(
                "Найди дом в Севане",
                "{\"success\":true,\"data\":{\"rooms\":[{\"id\":101,\"hotelName\":\"Lake House\",\"reviewCount\":0}]}}"
        );

        assertTrue(answer.isPresent());
        assertTrue(answer.get().contains("нет оценок"));
    }

    @Test
    void formatToolRooms_emptyResultsDoNotProduceRoomLinks() {
        Optional<String> answer = fastPath.formatToolRooms(
                "Найди двухкомнатную квартиру до 30 долларов",
                "{\"success\":true,\"data\":{\"rooms\":[]}}"
        );

        assertTrue(answer.isPresent());
        assertFalse(answer.get().contains("room-details-book"));
    }

    @Test
    void maximumPrice_readsCeilingsAndSkipsDatesRangesAndCounts() {
        assertEquals(new DirectSearchFastPath.PriceCap(200, true), fastPath.readMaximumPrice("deluxe in yerevan under 200").orElseThrow());
        assertEquals(new DirectSearchFastPath.PriceCap(50, false), fastPath.readMaximumPrice("квартира до 50 долларов").orElseThrow());
        assertEquals(new DirectSearchFastPath.PriceCap(80, true), fastPath.readMaximumPrice("что-то дешевле 80$").orElseThrow());
        assertEquals(new DirectSearchFastPath.PriceCap(100, false), fastPath.readMaximumPrice("от 50 до 100 долларов").orElseThrow());
        assertEquals(100.0, fastPath.readMaximumPrice("սենյակ 100-ից ցածր").orElseThrow().value());
        assertTrue(fastPath.readMaximumPrice("с 10 до 15 октября").isEmpty());
        assertTrue(fastPath.readMaximumPrice("с 10 до 15").isEmpty());
        assertTrue(fastPath.readMaximumPrice("до 3 гостей").isEmpty());
        assertTrue(fastPath.readMaximumPrice("рейтинг от 3 до 5 звёзд").isEmpty());
        assertTrue(fastPath.readMaximumPrice("дом в дилижане").isEmpty());
    }

    @Test
    void roomType_readsHotelCategories() {
        assertEquals("Deluxe", fastPath.readRoomType("find deluxe in yerevan").orElseThrow());
        assertEquals("Deluxe", fastPath.readRoomType("номер делюкс").orElseThrow());
        assertEquals("Suite", fastPath.readRoomType("номер люкс в ереване").orElseThrow());
        assertEquals("Standard", fastPath.readRoomType("стандартный номер").orElseThrow());
        assertTrue(fastPath.readRoomType("дом в севане").isEmpty());
    }

    @Test
    void wholeTripBudget_isLeftToTheModel() {
        assertFalse(fastPath.trySearch("Найди отель в Ереване за всё до 300 долларов").isPresent());
        verifyNoInteractions(aiToolExecutor);
    }

    @Test
    void followUpLocation_andMentionsLocation() {
        assertEquals("Gyumri", fastPath.followUpLocation("а в Гюмри?").orElseThrow().city());
        assertTrue(fastPath.followUpLocation("and near Dilijan").orElseThrow().near());
        assertTrue(fastPath.followUpLocation("покажи ещё").isEmpty());
        assertTrue(fastPath.mentionsLocation("Найди дом в Гюмри"));
        assertFalse(fastPath.mentionsLocation("Покажи ещё"));
    }

    @Test
    void nearVedi_searchesAroundTheTownEvenWithoutListingsThere() {
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[]}}
                """);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch("Найди дом рядом с Веди");

        assertTrue(answer.isPresent());
        verify(aiToolExecutor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains("\"nearCity\":\"Vedi\""));
    }

    @Test
    void unknownPlaceGetsASentenceInsteadOfErrorJson() {
        String error = """
                {"success":false,"toolName":"search_rooms","message":"Invalid city. Allowed values: Gyumri, Yerevan","errorCode":"VALIDATION_ERROR"}
                """;

        String reply = fastPath.formatToolFailure("а рядом с Мармашеном?", error, false).orElseThrow();

        assertFalse(reply.contains("{"));
        assertTrue(reply.contains("Гюмри") && reply.contains("Ереван"), reply);
    }

    @Test
    void otherToolErrorsAreLeftToTheModelUnlessItDumpsJson() {
        String error = """
                {"success":false,"toolName":"search_rooms","message":"radiusKm must be between 1 and 300","errorCode":"VALIDATION_ERROR"}
                """;

        assertTrue(fastPath.formatToolFailure("rooms near Sevan", error, false).isEmpty());
        assertTrue(fastPath.formatToolFailure("rooms near Sevan", error, true).orElseThrow().startsWith("I couldn't"));
        assertTrue(fastPath.formatToolFailure("rooms near Sevan", "{\"success\":true,\"data\":{}}", true).isEmpty());
    }

    @Test
    void morePageSaysWhichResultsTheseAreAndWhereFromTheSavedSearch() {
        String page = """
                {"success":true,"data":{"pageStart":4,"totalCount":9,"searchCities":["Yerevan"],"searchNear":false,"rooms":[
                {"id":4,"hotelName":"A","city":"Yerevan","address":"пр. Маштоца, 72, Yerevan","roomPrice":53},
                {"id":5,"hotelName":"B","city":"Yerevan","address":"ул. Сарьяна, 33, Yerevan","roomPrice":114},
                {"id":6,"hotelName":"C","city":"Yerevan","address":"ул. Пушкина, 46","roomPrice":82}]}}
                """;

        String reply = fastPath.formatToolRooms("ещё", page).orElseThrow();

        assertTrue(reply.startsWith("Ещё 3 (4–6 из 9)"), reply);
        assertTrue(reply.contains("Ереван"), reply);
        assertTrue(reply.contains("\n4. A") && reply.contains("\n6. C"), reply);
        assertFalse(reply.contains("Yerevan"), "city in English or repeated after the address: " + reply);
        assertTrue(reply.contains("напишите «ещё»"));
    }

    @Test
    void lastPageSaysThatIsEverything() {
        String page = """
                {"success":true,"data":{"pageStart":7,"totalCount":9,"searchCities":["Yerevan"],"rooms":[
                {"id":7,"hotelName":"D","city":"Yerevan","roomPrice":60},
                {"id":8,"hotelName":"E","city":"Yerevan","roomPrice":61},
                {"id":9,"hotelName":"F","city":"Yerevan","roomPrice":62}]}}
                """;

        String reply = fastPath.formatToolRooms("ещё", page).orElseThrow();

        assertTrue(reply.startsWith("Ещё 3 (7–9 из 9)"), reply);
        assertTrue(reply.endsWith("Это все варианты по этому запросу."), reply);
    }

    @Test
    void headerWithoutCityHasNoSpaceBeforeColon() {
        String reply = fastPath.formatToolRooms("покажи что есть", """
                {"success":true,"data":{"totalCount":9,"rooms":[{"id":1,"hotelName":"A","roomPrice":50}]}}
                """).orElseThrow();

        assertTrue(reply.startsWith("Нашёл 1 из 9:"), reply);
    }

    @Test
    void datedSearchMentionsAnApprovedEventThatRaisesDemand() {
        com.armastay.pricing.DemandService demand = mock(com.armastay.pricing.DemandService.class);
        var event = new com.armastay.pricing.DemandService.DemandEvent(1L, "Rock Night",
                LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 28), "Yerevan", "Opera", 0.9, null, false);
        when(demand.stayDemand(org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new com.armastay.pricing.DemandService.StayDemand(
                        com.armastay.pricing.DemandService.Level.HIGH, 0.9,
                        java.util.List.of(new com.armastay.pricing.DemandService.NightDemand(
                                LocalDate.of(2026, 11, 28), com.armastay.pricing.DemandService.Level.HIGH, 0.9,
                                java.util.List.of(event))), java.util.List.of()));
        fastPath.setDemandService(demand);
        when(aiToolExecutor.executeAsJson(eq(AiToolNames.SEARCH_AVAILABLE_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":7,"hotelName":"Opera Inn","roomPrice":80}]}}
                """);

        String reply = fastPath.trySearch("Найди отель в Ереване с 27 по 29 ноября").orElseThrow().reply();

        assertTrue(reply.contains("Rock Night (2026-11-28, Opera)"), reply);
        assertTrue(reply.contains("Спрос выше обычного"));
    }
}
