package com.armastay.ai.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeoDistanceTest {

    @Test
    void km_returnsZeroForSamePoint() {
        assertEquals(0.0, GeoDistance.km(40.55, 44.95, 40.55, 44.95), 0.001);
    }

    @Test
    void km_sevanToHrazdanIsWithinDefaultRadius() {
        // Approx centers from CityGeoCatalog
        double distance = GeoDistance.km(40.5550, 44.9531, 40.4975, 44.7662);
        assertTrue(distance > 5 && distance < 50, "distance=" + distance);
    }
}
