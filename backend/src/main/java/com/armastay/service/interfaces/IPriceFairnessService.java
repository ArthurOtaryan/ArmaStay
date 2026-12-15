package com.armastay.service.interfaces;

import com.armastay.pricing.PriceFairnessService;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Price traffic light as controllers and chat tools use it (README.md). */
public interface IPriceFairnessService {

    /** Full answer for one listing: colour, reasons, cheaper dates and listings. Empty: missing, hidden or feature off. */
    Optional<PriceFairnessService.PriceFairness> evaluate(Long roomId, LocalDate checkIn, LocalDate checkOut, Integer adults, String lang);

    /** Colours for up to 30 listings with the same dates, loaded in one pass. */
    Map<Long, PriceFairnessService.Light> batch(List<Long> roomIds, LocalDate checkIn, LocalDate checkOut, Integer adults);

    /**
     * Which of these listings are GREEN (search filter, CON-1). With dates the night prices of the stay are judged;
     * without dates the base price. "Not enough data" is not GREEN. Constant number of queries for any list size.
     */
    Set<Long> greenIds(Collection<Long> roomIds, LocalDate checkIn, LocalDate checkOut, Integer adults);

    boolean isEnabled();
}
