package com.armastay.config;

import org.junit.jupiter.api.Test;

import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeZoneConfigTest {

    @Test
    void apply_SetsArmeniaDefault() {
        new TimeZoneConfig().apply();
        assertEquals(TimeZoneConfig.ZONE_ID, TimeZone.getDefault().getID());
    }
}
