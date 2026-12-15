package com.armastay.pricing;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PriceFairnessServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 25);
    private static final LocalDate IN = TODAY.plusDays(10);
    private static final LocalDate OUT = IN.plusDays(2);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    // Yerevan centre and a point ~15 km away (Abovyan) and ~90 km away (Gyumri side).
    private static final double[] YEREVAN = {40.1811, 44.5136};
    private static final double[] ABOVYAN = {40.2739, 44.6256};
    private static final double[] FAR = {40.7894, 43.8475};

    private NightlyPriceResolver prices;
    private DemandService demand;
    private RoomRepository rooms;
    private PriceFairnessProperties properties;
    private PriceFairnessService service;
    /** Accepted event price per room id for the stay dates (multiplier on every night), as the host accepted it. */
    private final Map<Long, BigDecimal> eventPrice = new HashMap<>();
    private long nextId = 100;

    @BeforeEach
    void setUp() {
        prices = mock(NightlyPriceResolver.class);
        when(prices.nights(any(), any(), any(), any())).thenAnswer(call -> {
            Long id = call.getArgument(0);
            BigDecimal base = call.getArgument(1);
            LocalDate from = call.getArgument(2);
            LocalDate to = call.getArgument(3);
            List<NightlyPriceResolver.Night> nights = new ArrayList<>();
            for (LocalDate night = from; night.isBefore(to); night = night.plusDays(1)) {
                boolean eventNight = from.equals(IN) && eventPrice.containsKey(id);
                nights.add(new NightlyPriceResolver.Night(night, eventNight ? eventPrice.get(id) : base, eventNight));
            }
            return nights;
        });
        demand = mock(DemandService.class);
        when(demand.stayDemand(anyDouble(), anyDouble(), any(), any()))
                .thenReturn(new DemandService.StayDemand(DemandService.Level.NONE, 0, List.of(), List.of()));
        rooms = mock(RoomRepository.class);
        properties = new PriceFairnessProperties();
        service = new PriceFairnessService(rooms, prices, demand, new CityGeoCatalog(), properties,
                Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE));
    }

    private Room hotel(String city, double[] at, int price) {
        Room room = new Room();
        room.setId(nextId++);
        room.setHotelName("Hotel " + room.getId());
        room.setCity(city);
        room.setLatitude(at[0]);
        room.setLongitude(at[1]);
        room.setPropertyKind(PropertyKind.HOTEL);
        room.setRoomType("Deluxe");
        room.setMaxCapacity(2);
        room.setRoomPrice(BigDecimal.valueOf(price));
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        return room;
    }

    private List<Room> market(Room room, int... otherPrices) {
        List<Room> all = new ArrayList<>(List.of(room));
        for (int price : otherPrices) {
            all.add(hotel(room.getCity(), YEREVAN, price));
        }
        return all;
    }

    private PriceFairnessService.PriceFairness judge(Room room, List<Room> approved) {
        return service.evaluate(room, approved, ids(approved), IN, OUT, 2, "en");
    }

    private static Set<Long> ids(List<Room> list) {
        return list.stream().map(Room::getId).collect(Collectors.toSet());
    }

    @Test
    void colourThresholdsAreInclusiveAndConfigurable() {
        assertEquals(PriceFairnessService.Color.GREEN, service.colorOf(0.10));
        assertEquals(PriceFairnessService.Color.YELLOW, service.colorOf(0.1001));
        assertEquals(PriceFairnessService.Color.YELLOW, service.colorOf(0.30));
        assertEquals(PriceFairnessService.Color.RED, service.colorOf(0.31));
        assertEquals(PriceFairnessService.Color.GREEN, service.colorOf(-0.5), "cheaper is green");
        properties.setYellow(0.05);
        assertEquals(PriceFairnessService.Color.YELLOW, service.colorOf(0.08));
    }

    @Test
    void greenYellowAndRedAgainstTheMarketMedian() {
        Room usual = hotel("Yerevan", YEREVAN, 105);
        PriceFairnessService.PriceFairness green = judge(usual, market(usual, 90, 100, 110, 120, 100));
        assertEquals(PriceFairnessService.Color.GREEN, green.color());
        assertEquals(new BigDecimal("100.00"), green.market().median());
        assertEquals("CITY", green.market().scope());
        assertEquals(5, green.market().comparables());
        assertTrue(green.reasons().isEmpty());

        Room pricier = hotel("Yerevan", YEREVAN, 125);
        PriceFairnessService.PriceFairness yellow = judge(pricier, market(pricier, 90, 100, 110, 120, 100));
        assertEquals(PriceFairnessService.Color.YELLOW, yellow.color());
        assertEquals(0.25, yellow.deviation(), 1e-9);
        assertEquals(PriceFairnessService.ABOVE_MARKET, yellow.reasons().get(0).code());
        assertEquals("25% more than similar listings in this city (compared with 5).", yellow.reasons().get(0).text());

        Room expensive = hotel("Yerevan", YEREVAN, 160);
        assertEquals(PriceFairnessService.Color.RED, judge(expensive, market(expensive, 90, 100, 110, 120, 100)).color());
    }

    @Test
    void cheaperThanTheMarketIsGreenWithANote() {
        Room cheap = hotel("Yerevan", YEREVAN, 70);
        PriceFairnessService.PriceFairness result = judge(cheap, market(cheap, 90, 100, 110, 120, 100));
        assertEquals(PriceFairnessService.Color.GREEN, result.color());
        assertEquals(PriceFairnessService.BELOW_MARKET, result.reasons().get(0).code());
        assertEquals(30, result.reasons().get(0).details().get("percent"));
        assertTrue(result.cheaperListings().isEmpty(), "nothing is cheaper");
    }

    @Test
    void medianOfAnEvenNumberIsTheMeanOfTheMiddleTwo() {
        assertEquals(new BigDecimal("105.00"), PriceFairnessService.median(List.of(
                BigDecimal.valueOf(120), BigDecimal.valueOf(90), BigDecimal.valueOf(110), BigDecimal.valueOf(100))));
        assertEquals(new BigDecimal("100.50"), PriceFairnessService.median(List.of(new BigDecimal("100"), new BigDecimal("101"))));
    }

    @Test
    void withoutAMarketAndWithoutAnEventPriceThereIsNoTrafficLight() {
        Room alone = hotel("Yerevan", YEREVAN, 300);
        PriceFairnessService.PriceFairness result = judge(alone, market(alone, 100, 110));
        assertNull(result.market(), "two similar listings are not a market");
        assertFalse(result.enoughData());
        assertNull(result.color());
        assertEquals("Not enough similar listings to compare.", result.note());
    }

    @Test
    void tooFewInTheCityWidensToTheRadiusButNotBeyond() {
        Room room = hotel("Yerevan", YEREVAN, 100);
        List<Room> approved = market(room, 100, 100);
        approved.add(hotel("Abovyan", ABOVYAN, 100));
        approved.add(hotel("Abovyan", ABOVYAN, 100));
        approved.add(hotel("Gyumri", FAR, 10));

        PriceFairnessService.PriceFairness result = judge(room, approved);
        assertEquals("RADIUS", result.market().scope());
        assertEquals(4, result.market().comparables(), "2 in the city + 2 within 25 km; the far one is left out");
        assertEquals(new BigDecimal("100.00"), result.market().median());
    }

    @Test
    void onlySimilarListingsAreCompared() {
        Room room = hotel("Yerevan", YEREVAN, 100);
        List<Room> approved = market(room, 100, 100, 100);
        Room otherType = hotel("Yerevan", YEREVAN, 10);
        otherType.setRoomType("Standard");
        Room tooSmall = hotel("Yerevan", YEREVAN, 10);
        tooSmall.setMaxCapacity(1);
        Room house = hotel("Yerevan", YEREVAN, 10);
        house.setPropertyKind(PropertyKind.HOUSE);
        approved.addAll(List.of(otherType, tooSmall, house));

        assertEquals(3, judge(room, approved).market().comparables());
    }

    @Test
    void housesCompareByNumberOfRoomsPlusMinusOne() {
        Room house = hotel("Dilijan", new double[]{40.7417, 44.8636}, 100);
        house.setPropertyKind(PropertyKind.HOUSE);
        house.setApartmentRooms(3);
        List<Room> approved = new ArrayList<>(List.of(house));
        for (int roomsCount : new int[]{2, 3, 4, 6}) {
            Room other = hotel("Dilijan", new double[]{40.7417, 44.8636}, 100);
            other.setPropertyKind(PropertyKind.HOUSE);
            other.setRoomType("Apartment");
            other.setApartmentRooms(roomsCount);
            approved.add(other);
        }
        assertEquals(3, judge(house, approved).market().comparables(), "2, 3 and 4 rooms; 6 is too different");
    }

    @Test
    void anAcceptedEventPriceIsExplainedWithTheEventAndCalmerDates() {
        Room room = hotel("Yerevan", YEREVAN, 100);
        eventPrice.put(room.getId(), BigDecimal.valueOf(130));
        DemandService.DemandEvent concert = new DemandService.DemandEvent(7L, "Rock Night", IN, IN, "Yerevan", "Arena", 1.8,
                "https://tkt.am/e/7", false);
        when(demand.stayDemand(anyDouble(), anyDouble(), any(), any())).thenReturn(new DemandService.StayDemand(
                DemandService.Level.HIGH, 0.9, List.of(new DemandService.NightDemand(IN, DemandService.Level.HIGH, 0.9, List.of(concert))),
                List.of(new DemandService.CalmerStay(IN.plusDays(3), OUT.plusDays(3), DemandService.Level.NONE, 0))));

        PriceFairnessService.PriceFairness result = judge(room, market(room, 100, 100, 100, 100, 100));
        assertEquals(new BigDecimal("130.00"), result.quotedPerNight());
        assertEquals(0.30, result.eventUplift(), 1e-9);
        assertEquals(PriceFairnessService.Color.YELLOW, result.color(), "deviation = max(event 30%, market 30%)");
        PriceFairnessService.Reason event = result.reasons().get(0);
        assertEquals(PriceFairnessService.EVENT_DEMAND, event.code());
        assertEquals("+30% over the usual price: \"Rock Night\", " + IN.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM"))
                + ", 1.8 km away.", event.text());
        assertEquals("https://tkt.am/e/7", event.details().get("sourceUrl"));
        assertEquals(PriceFairnessService.ABOVE_MARKET, result.reasons().get(1).code());

        PriceFairnessService.CheaperDates shift = result.cheaperDates().get(0);
        assertEquals(IN.plusDays(3), shift.checkIn());
        assertEquals(new BigDecimal("200"), shift.total());
        assertEquals(new BigDecimal("60"), shift.saving(), "260 for the event nights, 200 three days later");
    }

    @Test
    void anEventPriceWithoutAMarketStillGivesAColour() {
        Room room = hotel("Yerevan", YEREVAN, 100);
        eventPrice.put(room.getId(), BigDecimal.valueOf(140));
        PriceFairnessService.PriceFairness result = judge(room, List.of(room));
        assertNull(result.market());
        assertTrue(result.enoughData());
        assertEquals(PriceFairnessService.Color.RED, result.color());
        assertEquals("+40% over this listing's usual price: the host accepted an event price for these dates.",
                result.reasons().get(0).text());
    }

    @Test
    void cheaperFreeSimilarListingsCheapestFirstWithDistance() {
        Room room = hotel("Yerevan", YEREVAN, 150);
        List<Room> approved = market(room, 90, 100, 110, 120, 130);
        Room busy = approved.get(1);
        Set<Long> free = ids(approved);
        free.remove(busy.getId());

        List<PriceFairnessService.CheaperListing> options = service.evaluate(room, approved, free, IN, OUT, 2, "en").cheaperListings();
        assertEquals(List.of(new BigDecimal("100.00"), new BigDecimal("110.00"), new BigDecimal("120.00")),
                options.stream().map(PriceFairnessService.CheaperListing::perNight).toList(), "the 90 one is booked");
        assertEquals(0.0, options.get(0).distanceKm());
    }

    @Test
    void reasonsInRussianAndArmenian() {
        Room room = hotel("Yerevan", YEREVAN, 125);
        List<Room> approved = market(room, 90, 100, 110, 120, 100);
        assertEquals("На 25% дороже похожих объявлений в этом городе (сравнили с 5).",
                service.evaluate(room, approved, ids(approved), IN, OUT, 2, "ru").reasons().get(0).text());
        assertEquals("25%-ով թանկ է նմանատիպ հայտարարություններից այս քաղաքում (համեմատվել է 5-ի հետ)։",
                service.evaluate(room, approved, ids(approved), IN, OUT, 2, "hy").reasons().get(0).text());
        Room alone = hotel("Yerevan", YEREVAN, 100);
        assertEquals("Недостаточно похожих объявлений для сравнения.",
                service.evaluate(alone, List.of(alone), Set.of(), IN, OUT, 2, "ru").note());
    }

    @Test
    void batchLoadsEverythingOnceAndSkipsHiddenListings() {
        Room cheap = hotel("Yerevan", YEREVAN, 80);
        Room usual = hotel("Yerevan", YEREVAN, 100);
        Room event = hotel("Yerevan", YEREVAN, 100);
        List<Room> approved = market(cheap, 100, 100, 110);
        approved.add(usual);
        approved.add(event);
        when(rooms.findByModerationStatus(any(), any())).thenReturn(approved);
        when(prices.nightsForRooms(any(), any(), any())).thenAnswer(call -> {
            Map<Long, BigDecimal> bases = call.getArgument(0);
            Map<Long, List<NightlyPriceResolver.Night>> out = new java.util.LinkedHashMap<>();
            bases.forEach((id, base) -> out.put(id, List.of(
                    new NightlyPriceResolver.Night(IN, id.equals(event.getId()) ? BigDecimal.valueOf(150) : base, id.equals(event.getId())),
                    new NightlyPriceResolver.Night(IN.plusDays(1), id.equals(event.getId()) ? BigDecimal.valueOf(150) : base, id.equals(event.getId())))));
            return out;
        });

        Map<Long, PriceFairnessService.Light> lights = service.batch(List.of(cheap.getId(), usual.getId(), event.getId(), 999L), IN, OUT, 2);

        org.mockito.Mockito.verify(rooms, org.mockito.Mockito.times(1)).findByModerationStatus(any(), any());
        org.mockito.Mockito.verify(prices, org.mockito.Mockito.times(1)).nightsForRooms(any(), any(), any());
        org.mockito.Mockito.verify(prices, org.mockito.Mockito.never()).nights(any(), any(), any(), any());
        assertEquals(3, lights.size(), "the unknown id is left out");
        assertEquals(List.of("BELOW_MARKET"), lights.get(cheap.getId()).reasonCodes());
        assertEquals(PriceFairnessService.Color.GREEN, lights.get(usual.getId()).color());
        assertEquals(PriceFairnessService.Color.RED, lights.get(event.getId()).color());
        assertEquals(50, lights.get(event.getId()).deviationPct());
        assertEquals(List.of("EVENT_DEMAND", "ABOVE_MARKET"), lights.get(event.getId()).reasonCodes());

        assertThrows(IllegalArgumentException.class, () -> service.batch(java.util.Collections.nCopies(31, 1L), IN, OUT, 2));
        assertThrows(IllegalArgumentException.class, () -> service.batch(List.of(1L), IN, IN, 2));
    }

    @Test
    void publicEntryValidatesDatesAndHidesUnapprovedListings() {
        Room room = hotel("Yerevan", YEREVAN, 100);
        Room pending = hotel("Yerevan", YEREVAN, 100);
        pending.setModerationStatus(RoomModerationStatus.PENDING);
        when(rooms.findById(room.getId())).thenReturn(Optional.of(room));
        when(rooms.findById(pending.getId())).thenReturn(Optional.of(pending));
        when(rooms.findByModerationStatus(any(), any())).thenReturn(market(room, 100, 100, 100));
        when(rooms.findAvailableRoomsByDates(any(), any(), any())).thenReturn(List.of());

        assertThrows(IllegalArgumentException.class, () -> service.evaluate(room.getId(), TODAY.minusDays(1), TODAY.plusDays(1), 2, "en"));
        assertThrows(IllegalArgumentException.class, () -> service.evaluate(room.getId(), IN, IN, 2, "en"));
        assertThrows(IllegalArgumentException.class, () -> service.evaluate(room.getId(), IN, IN.plusDays(61), 2, "en"));
        assertTrue(service.evaluate(pending.getId(), IN, OUT, 2, "en").isEmpty());
        assertTrue(service.evaluate(999L, IN, OUT, 2, "en").isEmpty());
        assertEquals(PriceFairnessService.Color.GREEN, service.evaluate(room.getId(), IN, OUT, null, "en").orElseThrow().color());

        properties.setEnabled(false);
        assertTrue(service.evaluate(room.getId(), IN, OUT, 2, "en").isEmpty(), "feature off");
    }
}
