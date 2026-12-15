package com.armastay.dto;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class ReviewDTOTest {

    @Test
    void testDefaultConstructor() {
        ReviewDTO reviewDTO = new ReviewDTO();
        assertNull(reviewDTO.getId());
        assertNull(reviewDTO.getRating());
        assertNull(reviewDTO.getComment());
        assertNull(reviewDTO.getCreatedAt());
        assertNull(reviewDTO.getUser());
        assertNull(reviewDTO.getRoom());
    }

    @Test
    void testSettersAndGetters() {
        ReviewDTO reviewDTO = new ReviewDTO();
        LocalDateTime now = LocalDateTime.now();
        UserDTO user = new UserDTO();
        RoomDTO room = new RoomDTO();
        
        reviewDTO.setId(1L);
        reviewDTO.setRating(5);
        reviewDTO.setComment("Great experience!");
        reviewDTO.setCreatedAt(now);
        reviewDTO.setUser(user);
        reviewDTO.setRoom(room);

        assertEquals(1L, reviewDTO.getId());
        assertEquals(5, reviewDTO.getRating());
        assertEquals("Great experience!", reviewDTO.getComment());
        assertEquals(now, reviewDTO.getCreatedAt());
        assertEquals(user, reviewDTO.getUser());
        assertEquals(room, reviewDTO.getRoom());
    }

    @Test
    void testEqualsAndHashCode() {
        ReviewDTO reviewDTO1 = new ReviewDTO();
        reviewDTO1.setId(1L);
        reviewDTO1.setRating(5);
        reviewDTO1.setComment("Great!");

        ReviewDTO reviewDTO2 = new ReviewDTO();
        reviewDTO2.setId(1L);
        reviewDTO2.setRating(5);
        reviewDTO2.setComment("Great!");

        ReviewDTO reviewDTO3 = new ReviewDTO();
        reviewDTO3.setId(2L);
        reviewDTO3.setRating(3);
        reviewDTO3.setComment("Average");

        assertEquals(reviewDTO1, reviewDTO2);
        assertNotEquals(reviewDTO1, reviewDTO3);
        assertEquals(reviewDTO1.hashCode(), reviewDTO2.hashCode());
        assertNotEquals(reviewDTO1.hashCode(), reviewDTO3.hashCode());
    }

    @Test
    void testToString() {
        ReviewDTO reviewDTO = new ReviewDTO();
        reviewDTO.setId(1L);
        reviewDTO.setRating(5);
        reviewDTO.setComment("Great experience!");
        reviewDTO.setCreatedAt(LocalDateTime.of(2024, 1, 1, 12, 0));

        String expected = "ReviewDTO(id=1, rating=5, comment=Great experience!, " +
                         "createdAt=2024-01-01T12:00, hostReply=null, hostReplyAt=null, user=null, room=null)";
        assertEquals(expected, reviewDTO.toString());
    }
} 