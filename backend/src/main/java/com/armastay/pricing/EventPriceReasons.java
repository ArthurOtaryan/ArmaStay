package com.armastay.pricing;

import com.armastay.entity.Event;
import com.armastay.entity.PriceAdjustment;
import com.armastay.entity.Room;
import com.armastay.repository.EventRepository;
import com.armastay.repository.PriceAdjustmentRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Why a night costs more: the price the host accepted, next to the usual one, and the event it was accepted for. */
@Component
public class EventPriceReasons {

    /** @param eventTitle null when the event is gone or no longer takes place; the accepted price still applies */
    public record Reason(LocalDate date, BigDecimal basePrice, BigDecimal price, int percent, String eventTitle) {
    }

    private final PriceAdjustmentRepository adjustmentRepository;
    private final EventRepository eventRepository;

    public EventPriceReasons(PriceAdjustmentRepository adjustmentRepository, EventRepository eventRepository) {
        this.adjustmentRepository = adjustmentRepository;
        this.eventRepository = eventRepository;
    }

    /** One entry per night with an accepted event price, by date. Same numbers as {@link NightlyPriceResolver}. */
    public List<Reason> forStay(Room room, LocalDate checkIn, LocalDate checkOut) {
        if (room.getRoomPrice() == null) {
            return List.of();
        }
        List<PriceAdjustment> accepted = adjustmentRepository.findAccepted(room.getId(), checkIn, checkOut);
        Map<Long, Event> events = eventRepository.findAllById(accepted.stream().map(PriceAdjustment::getEventId)
                        .filter(Objects::nonNull).distinct().toList()).stream()
                .filter(event -> event.getStatus().isActive())
                .collect(Collectors.toMap(Event::getId, Function.identity()));
        return accepted.stream().sorted(java.util.Comparator.comparing(PriceAdjustment::getStayDate)).map(price -> {
            Event event = price.getEventId() == null ? null : events.get(price.getEventId());
            return new Reason(price.getStayDate(), room.getRoomPrice(),
                    EventDemandPricing.price(room.getRoomPrice(), price.getMultiplier()),
                    price.getMultiplier().subtract(BigDecimal.ONE).movePointRight(2).intValue(),
                    event == null ? null : event.getTitle());
        }).toList();
    }
}
