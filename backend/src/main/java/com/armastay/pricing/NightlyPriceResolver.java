package com.armastay.pricing;

import com.armastay.entity.PriceAdjustment;
import com.armastay.entity.Room;
import com.armastay.repository.PriceAdjustmentRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Price of each night of a stay: the listing's base price, times the multiplier the host accepted for
 * that night (if any). With no accepted adjustments every night is the base price, so totals are
 * exactly what they were before event pricing existed.
 */
@Component
public class NightlyPriceResolver {

    public record Night(LocalDate date, BigDecimal price, boolean adjusted) {
    }

    private final PriceAdjustmentRepository adjustmentRepository;

    public NightlyPriceResolver(PriceAdjustmentRepository adjustmentRepository) {
        this.adjustmentRepository = adjustmentRepository;
    }

    public List<Night> nights(Long roomId, BigDecimal basePrice, LocalDate checkIn, LocalDate checkOut) {
        List<Night> nights = new ArrayList<>();
        if (basePrice == null || checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            return nights;
        }
        Map<LocalDate, PriceAdjustment> accepted = roomId == null ? Map.of()
                : adjustmentRepository.findAccepted(roomId, checkIn, checkOut).stream()
                .collect(Collectors.toMap(PriceAdjustment::getStayDate, Function.identity(), (a, b) -> a));
        for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
            PriceAdjustment adjustment = accepted.get(night);
            nights.add(adjustment == null
                    ? new Night(night, basePrice, false)
                    : new Night(night, EventDemandPricing.price(basePrice, adjustment.getMultiplier()), true));
        }
        return nights;
    }

    /** Nights of the same stay for many listings (base price per room id), with one query for the accepted prices. */
    public Map<Long, List<Night>> nightsForRooms(Map<Long, BigDecimal> basePrices, LocalDate checkIn, LocalDate checkOut) {
        Map<Long, List<Night>> result = new java.util.LinkedHashMap<>();
        if (basePrices.isEmpty() || checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            return result;
        }
        Map<Long, Map<LocalDate, PriceAdjustment>> accepted = adjustmentRepository.findAcceptedForRooms(basePrices.keySet(), checkIn, checkOut)
                .stream()
                .collect(Collectors.groupingBy(PriceAdjustment::getRoomId,
                        Collectors.toMap(PriceAdjustment::getStayDate, Function.identity(), (a, b) -> a)));
        basePrices.forEach((roomId, base) -> {
            List<Night> nights = new ArrayList<>();
            Map<LocalDate, PriceAdjustment> forRoom = accepted.getOrDefault(roomId, Map.of());
            for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
                PriceAdjustment adjustment = forRoom.get(night);
                nights.add(adjustment == null
                        ? new Night(night, base, false)
                        : new Night(night, EventDemandPricing.price(base, adjustment.getMultiplier()), true));
            }
            result.put(roomId, nights);
        });
        return result;
    }

    public List<BigDecimal> nightlyPrices(Room room, LocalDate checkIn, LocalDate checkOut) {
        if (room == null) {
            return List.of();
        }
        return nights(room.getId(), room.getRoomPrice(), checkIn, checkOut).stream().map(Night::price).toList();
    }
}
