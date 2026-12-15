package com.armastay.pricing;

import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HouseStayRulesTest {

    @Test
    void oneNightRejectedWhenHouseMinNightsIsThree() {
        Room house = new Room();
        house.setPropertyKind(PropertyKind.HOUSE);
        house.setMinNights(3);

        String message = HouseStayRules.violationMessage(
                house,
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 11)
        );

        assertEquals("Stay must be at least 3 nights for this house", message);
    }

    @Test
    void threeNightsAllowedWhenMinNightsIsThree() {
        Room house = new Room();
        house.setPropertyKind(PropertyKind.HOUSE);
        house.setMinNights(3);

        assertNull(HouseStayRules.violationMessage(
                house,
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 13)
        ));
    }

    @Test
    void hotelIgnoresMinNights() {
        Room hotel = new Room();
        hotel.setPropertyKind(PropertyKind.HOTEL);
        hotel.setMinNights(3);

        assertNull(HouseStayRules.violationMessage(
                hotel,
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 11)
        ));
    }
}
