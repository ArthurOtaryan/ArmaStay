package com.armastay.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OurExceptionTest {

    @Test
    void messageOnly_defaultsToNotFound() {
        OurException exception = new OurException("Room Not Found");
        assertEquals("Room Not Found", exception.getMessage());
        assertEquals(404, exception.getStatusCode());
    }

    @Test
    void explicitStatus_isPreserved() {
        OurException exception = new OurException("Too many guests", 400);
        assertEquals(400, exception.getStatusCode());
    }
}
