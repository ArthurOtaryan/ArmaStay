package com.armastay.routes;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.Itinerary;
import com.armastay.entity.ItineraryLeg;
import com.armastay.entity.ItineraryStatus;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.pricing.NightlyPriceResolver;
import com.armastay.pricing.StayPricePolicy;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ItineraryLegRepository;
import com.armastay.repository.ItineraryRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.interfaces.IRouteBookingService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Creates and shows routes; the hold itself is {@link RouteBookingSaga}. */
@Service
public class RouteBookingService implements IRouteBookingService {

    static final int MAX_OPEN_ROUTES = 3;
    private static final List<ItineraryStatus> OPEN = List.of(ItineraryStatus.DRAFT, ItineraryStatus.HOLDING, ItineraryStatus.PAYING);
    private static final Pattern FAILED_LEG = Pattern.compile("^Leg (\\d+):");

    private final ItineraryRepository itineraryRepository;
    private final ItineraryLegRepository legRepository;
    private final RoomRepository roomRepository;
    private final BookingRepository bookingRepository;
    private final NightlyPriceResolver nightlyPriceResolver;
    private final RouteBookingSaga saga;
    private final Clock clock;
    private RouteDemoTrap demoTrap;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setDemoTrap(RouteDemoTrap demoTrap) {
        this.demoTrap = demoTrap;
    }

    public RouteBookingService(ItineraryRepository itineraryRepository, ItineraryLegRepository legRepository,
                               RoomRepository roomRepository, BookingRepository bookingRepository,
                               NightlyPriceResolver nightlyPriceResolver, RouteBookingSaga saga, Clock clock) {
        this.itineraryRepository = itineraryRepository;
        this.legRepository = legRepository;
        this.roomRepository = roomRepository;
        this.bookingRepository = bookingRepository;
        this.nightlyPriceResolver = nightlyPriceResolver;
        this.saga = saga;
        this.clock = clock;
    }

    @Override
    public Response book(User guest, BookRequest body) {
        try {
            if (body == null || body.request() == null) {
                throw new OurException("Route is required", 400);
            }
            RouteRequest request = body.request();
            List<String> problems = request.problems(LocalDate.now(clock));
            if (!problems.isEmpty()) {
                throw new OurException("Check the route: " + String.join(", ", problems), 400);
            }
            if (body.roomIds() == null || body.roomIds().size() != request.legs().size()) {
                throw new OurException("Choose one listing for every stop", 400);
            }
            long open = itineraryRepository.findByGuestIdOrderByCreatedAtDesc(guest.getId()).stream()
                    .filter(route -> OPEN.contains(route.getStatus())).count();
            if (open >= MAX_OPEN_ROUTES) {
                throw new OurException("Finish or cancel your other routes first (at most " + MAX_OPEN_ROUTES + " at a time)", 409);
            }

            Itinerary itinerary = new Itinerary();
            itinerary.setGuestId(guest.getId());
            itinerary.setAdults(request.adultsOrOne());
            itinerary.setChildren(request.childrenOrZero());
            int guests = itinerary.getAdults() + itinerary.getChildren();
            List<RoutePlanner.DatedLeg> dated = RoutePlanner.dated(request, 0);
            for (int i = 0; i < dated.size(); i++) {
                RoutePlanner.DatedLeg leg = dated.get(i);
                Long roomId = body.roomIds().get(i);
                Room room = roomId == null ? null : roomRepository.findById(roomId).orElse(null);
                if (room == null) {
                    throw new OurException("Leg " + leg.seq() + ": listing not found", 404);
                }
                if (room.getCity() == null || !room.getCity().equalsIgnoreCase(leg.place())) {
                    throw new OurException("Leg " + leg.seq() + ": the listing is not in " + leg.place(), 400);
                }
                ItineraryLeg entity = new ItineraryLeg();
                entity.setSeq(leg.seq());
                entity.setPlace(leg.place());
                entity.setRoomId(roomId);
                entity.setCheckIn(leg.checkIn());
                entity.setCheckOut(leg.checkOut());
                entity.setPriceTotal(estimate(room, leg.checkIn(), leg.checkOut(), guests));
                itinerary.addLeg(entity);
            }
            ItineraryRules.requireValid(itinerary.getLegs());
            Itinerary saved = itineraryRepository.save(itinerary);
            if (Boolean.TRUE.equals(body.demoTakeMiddle()) && demoTrap != null) {
                demoTrap.arm(saved.getId()); // no-op unless routes.demo.enabled (dev)
            }
            Itinerary result = saga.hold(saved.getId());
            int status = result.getStatus() == ItineraryStatus.HOLDING ? 200 : 409;
            return reply(status, status == 200 ? "All stays are held" : result.getFailureReason(), view(result.getId()));
        } catch (OurException exception) {
            return reply(exception.getStatusCode(), exception.getMessage(), null);
        }
    }

    /** Price shown before the hold (the hold then stores the booking's own total). */
    private BigDecimal estimate(Room room, LocalDate checkIn, LocalDate checkOut, int guests) {
        StayPricePolicy.StayQuote quote = StayPricePolicy.quote(nightlyPriceResolver.nightlyPrices(room, checkIn, checkOut), guests);
        return quote == null || quote.total() == null ? BigDecimal.ZERO : quote.total();
    }

    @Override
    public Response myRoutes(User guest) {
        List<ItineraryView> routes = itineraryRepository.findByGuestIdOrderByCreatedAtDesc(guest.getId()).stream()
                .map(route -> view(route.getId())).toList();
        return reply(200, "successful", routes);
    }

    @Override
    public Response route(User guest, Long itineraryId) {
        Itinerary itinerary = itineraryId == null ? null : itineraryRepository.findById(itineraryId).orElse(null);
        if (itinerary == null || !itinerary.getGuestId().equals(guest.getId())) {
            return reply(404, "Route not found", null); // someone else's route looks like a missing one
        }
        return reply(200, "successful", view(itineraryId));
    }

    @Override
    public int expireHolds() {
        int expired = 0;
        for (Itinerary route : itineraryRepository.findByStatusInAndHoldExpiresAtBefore(
                List.of(ItineraryStatus.HOLDING), LocalDateTime.now(clock))) {
            if (saga.expire(route.getId())) {
                expired++;
            }
        }
        return expired;
    }

    ItineraryView view(Long itineraryId) {
        Itinerary itinerary = itineraryRepository.findById(itineraryId).orElseThrow();
        List<ItineraryLeg> legs = legRepository.findByItineraryIdOrderBySeqAsc(itineraryId);
        Map<Long, Room> rooms = roomRepository.findAllById(legs.stream().map(ItineraryLeg::getRoomId).toList()).stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        Map<Long, Booking> bookings = bookingRepository.findAllById(legs.stream().map(ItineraryLeg::getBookingId)
                        .filter(id -> id != null).toList()).stream()
                .collect(Collectors.toMap(Booking::getId, Function.identity()));
        List<ItineraryView.Leg> views = new ArrayList<>();
        for (ItineraryLeg leg : legs) {
            Room room = rooms.get(leg.getRoomId());
            Booking booking = leg.getBookingId() == null ? null : bookings.get(leg.getBookingId());
            String title = room == null ? "" : room.getHotelName()
                    + (room.getRoomType() != null && !"House".equalsIgnoreCase(room.getRoomType()) ? " · " + room.getRoomType() : "");
            views.add(new ItineraryView.Leg(leg.getSeq(), leg.getPlace(), leg.getRoomId(), title,
                    room == null ? null : room.getRoomPhotoUrl(), leg.getCheckIn(), leg.getCheckOut(), leg.getPriceTotal(),
                    leg.getStatus().name(), booking == null ? null : booking.getBookingConfirmationCode(),
                    room == null || room.getCancellationPolicy() == null ? null
                            : room.getCancellationPolicy().name().toUpperCase(Locale.ROOT)));
        }
        Integer failedLeg = null;
        if (itinerary.getFailureReason() != null) {
            Matcher matcher = FAILED_LEG.matcher(itinerary.getFailureReason());
            if (matcher.find()) {
                failedLeg = Integer.parseInt(matcher.group(1));
            }
        }
        return new ItineraryView(itinerary.getId(), itinerary.getStatus().name(), itinerary.getAdults(),
                itinerary.getChildren(), itinerary.getTotalPrice(), itinerary.getHoldExpiresAt(),
                itinerary.getFailureReason(), failedLeg, itinerary.getCreatedAt(), views);
    }

    private static Response reply(int status, String message, Object data) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        response.setData(data);
        return response;
    }
}
