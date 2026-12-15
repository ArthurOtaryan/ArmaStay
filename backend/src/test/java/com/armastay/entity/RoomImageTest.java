package com.armastay.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoomImageTest {

    @Test
    void testPrimaryFlagAndOrder() {
        Room room = new Room();
        RoomImage image = new RoomImage();
        image.setId(10L);
        image.setUrl("https://example.com/a.jpg");
        image.setCloudinaryPublicId("abc");
        image.setDisplayOrder(2);
        image.setPrimary(true);
        image.setRoom(room);

        assertEquals(10L, image.getId());
        assertEquals("https://example.com/a.jpg", image.getUrl());
        assertEquals("abc", image.getCloudinaryPublicId());
        assertEquals(2, image.getDisplayOrder());
        assertTrue(image.isPrimary());
        assertEquals(room, image.getRoom());
    }
}
