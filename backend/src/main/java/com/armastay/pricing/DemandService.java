package com.armastay.pricing;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.dto.Response;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.entity.Room;
import com.armastay.repository.EventRepository;
import com.armastay.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Demand index from approved events near a place: the same impact formula as the host price
 * suggestion, without the price part. A guest sees a notice only when a real approved event is behind it.
 */
@Service
public class DemandService {

    public enum Level { NONE, ELEVATED, HIGH }

    public record DemandEvent(Long id, String title, LocalDate startsOn, LocalDate endsOn, String city,
                              String venueName, double distanceKm, String sourceUrl, boolean demo) {
    }

    public record DemandSignal(Level level, double score, List<DemandEvent> events) {
        public static final DemandSignal NONE = new DemandSignal(Level.NONE, 0, List.of());
    }

    public record NightDemand(LocalDate date, Level level, double score, List<DemandEvent> events) {
    }

    public record CalmerStay(LocalDate checkIn, LocalDate checkOut, Level level, double score) {
    }

    /** Nights with raised demand, the strongest level, and up to three shifted stays (±3 days) with less demand. */
    public record StayDemand(Level level, double score, List<NightDemand> nights, List<CalmerStay> calmerDates) {
    }

    private static final int MAX_SHIFT_DAYS = 3;
    private static final int MAX_NIGHTS = 60;

    private final EventRepository eventRepository;
    private final RoomRepository roomRepository;
    private final CityGeoCatalog cityGeoCatalog;
    private final EventImpact eventImpact;
    private final Clock clock;

    public DemandService(EventRepository eventRepository, RoomRepository roomRepository, CityGeoCatalog cityGeoCatalog,
                         EventImpact eventImpact, Clock clock) {
        this.eventRepository = eventRepository;
        this.roomRepository = roomRepository;
        this.cityGeoCatalog = cityGeoCatalog;
        this.eventImpact = eventImpact;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DemandSignal demandFor(double latitude, double longitude, LocalDate date) {
        return signal(approvedFrom(date), latitude, longitude, date);
    }

    @Transactional(readOnly = true)
    public StayDemand stayDemand(double latitude, double longitude, LocalDate checkIn, LocalDate checkOut) {
        List<Event> events = approvedFrom(checkIn.minusDays(MAX_SHIFT_DAYS));
        List<NightDemand> nights = new ArrayList<>();
        Level strongest = Level.NONE;
        double total = 0;
        for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
            DemandSignal signal = signal(events, latitude, longitude, night);
            total += signal.score();
            if (signal.level() != Level.NONE) {
                nights.add(new NightDemand(night, signal.level(), round(signal.score()), signal.events()));
                strongest = signal.level().compareTo(strongest) > 0 ? signal.level() : strongest;
            }
        }
        List<CalmerStay> calmer = strongest == Level.NONE ? List.of() : calmerStays(events, latitude, longitude, checkIn, checkOut, total);
        return new StayDemand(strongest, round(total), nights, calmer);
    }

    /** Public endpoint body for GET /rooms/{id}/demand. */
    @Transactional(readOnly = true)
    public Response roomDemand(Long roomId, LocalDate checkIn, LocalDate checkOut) {
        Response response = new Response();
        LocalDate today = LocalDate.now(clock);
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn) || checkIn.isBefore(today)
                || ChronoUnit.DAYS.between(checkIn, checkOut) > MAX_NIGHTS) {
            response.setStatusCode(400);
            response.setMessage("Give checkIn and checkOut: future dates, checkOut after checkIn, at most " + MAX_NIGHTS + " nights");
            return response;
        }
        Optional<double[]> place = roomRepository.findById(roomId).flatMap(this::coordinates);
        if (place.isEmpty()) {
            response.setStatusCode(404);
            response.setMessage("Room not found");
            return response;
        }
        StayDemand demand = stayDemand(place.get()[0], place.get()[1], checkIn, checkOut);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("level", demand.level().name());
        data.put("score", demand.score());
        data.put("nights", demand.nights());
        data.put("calmerDates", demand.calmerDates());
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(data);
        return response;
    }

    private Optional<double[]> coordinates(Room room) {
        if (room.getLatitude() != null && room.getLongitude() != null) {
            return Optional.of(new double[]{room.getLatitude(), room.getLongitude()});
        }
        return cityGeoCatalog.findCenter(room.getCity()).map(center -> new double[]{center.latitude(), center.longitude()});
    }

    private List<CalmerStay> calmerStays(List<Event> events, double latitude, double longitude,
                                         LocalDate checkIn, LocalDate checkOut, double currentTotal) {
        LocalDate today = LocalDate.now(clock);
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        List<CalmerStay> options = new ArrayList<>();
        for (int shift = -MAX_SHIFT_DAYS; shift <= MAX_SHIFT_DAYS; shift++) {
            LocalDate start = checkIn.plusDays(shift);
            if (shift == 0 || start.isBefore(today)) {
                continue;
            }
            double total = 0;
            Level strongest = Level.NONE;
            for (int night = 0; night < nights; night++) {
                DemandSignal signal = signal(events, latitude, longitude, start.plusDays(night));
                total += signal.score();
                strongest = signal.level().compareTo(strongest) > 0 ? signal.level() : strongest;
            }
            if (total < currentTotal - 1e-9) {
                options.add(new CalmerStay(start, start.plusDays(nights), strongest, round(total)));
            }
        }
        // Least demand first; on a tie, the stay closest to the dates the guest picked.
        options.sort(Comparator.comparingDouble(CalmerStay::score)
                .thenComparingLong(stay -> Math.abs(ChronoUnit.DAYS.between(checkIn, stay.checkIn()))));
        return options.stream().limit(3).toList();
    }

    DemandSignal signal(List<Event> events, double latitude, double longitude, LocalDate date) {
        double score = 0;
        List<DemandEvent> causes = new ArrayList<>();
        for (Event event : events) {
            if (!eventImpact.coversNight(event, date)) {
                continue;
            }
            double km = eventImpact.distanceKm(event, latitude, longitude);
            double impact = eventImpact.impact(event, km);
            if (impact <= 0) {
                continue;
            }
            score += impact;
            causes.add(new DemandEvent(event.getId(), event.getTitle(), event.getStartsOn(), event.getEndsOn(),
                    event.getCity(), event.getVenueName(), round(km), event.getSourceUrl(), event.isDemo()));
        }
        EventImpactProperties weights = eventImpact.properties();
        Level level = score >= weights.getHighThreshold() ? Level.HIGH
                : score >= weights.getElevatedThreshold() ? Level.ELEVATED : Level.NONE;
        return level == Level.NONE ? new DemandSignal(Level.NONE, round(score), List.of()) : new DemandSignal(level, round(score), causes);
    }

    private List<Event> approvedFrom(LocalDate date) {
        return eventRepository.findActiveFrom(date);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
