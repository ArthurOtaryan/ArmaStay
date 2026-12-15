package com.armastay.service.implementations;

import com.armastay.exception.OurException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EventSourceUrlTest {

    @Test
    void keepsWebLinks() {
        assertEquals("https://tkt.am/e/7", EventService.webUrlOrThrow(" https://tkt.am/e/7 "));
        assertEquals("http://example.com", EventService.webUrlOrThrow("http://example.com"));
        assertNull(EventService.webUrlOrThrow("  "));
        assertNull(EventService.webUrlOrThrow(null));
    }

    @Test
    void refusesScriptAndOtherSchemes() {
        assertThrows(OurException.class, () -> EventService.webUrlOrThrow("javascript:alert(1)"));
        assertThrows(OurException.class, () -> EventService.webUrlOrThrow("JAVASCRIPT:alert(1)"));
        assertThrows(OurException.class, () -> EventService.webUrlOrThrow("data:text/html,x"));
        assertThrows(OurException.class, () -> EventService.webUrlOrThrow("https://a.am/x y"));
    }
}
