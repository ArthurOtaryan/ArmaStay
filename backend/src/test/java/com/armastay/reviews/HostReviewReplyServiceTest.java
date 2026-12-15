package com.armastay.reviews;

import com.armastay.dto.Response;
import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.ReviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HostReviewReplyServiceTest {

    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-08T08:00:00Z"), ZoneId.of("Asia/Yerevan"));
    private final HostReviewReplyService service = new HostReviewReplyService(reviews, clock);
    private User host;
    private Review review;

    @BeforeEach
    void setUp() {
        host = user(7L);
        Room room = new Room();
        room.setId(3L);
        room.setOwner(host);
        review = new Review();
        review.setId(11L);
        review.setRating(4);
        review.setComment("Good");
        review.setRoom(room);
        review.setUser(user(1L));
        when(reviews.findWithAuthorsByIds(List.of(11L))).thenReturn(List.of(review));
        when(reviews.save(any(Review.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void ownerRepliesAndTheReplyIsTrimmedAndDated() {
        Response response = service.reply(host, 11L, "  Thank you!  ");

        assertEquals(200, response.getStatusCode());
        assertEquals("Thank you!", review.getHostReply());
        assertEquals(LocalDateTime.of(2026, 12, 8, 12, 0), review.getHostReplyAt());
        assertEquals("Thank you!", response.getReview().getHostReply());
    }

    @Test
    void anotherHostGetsNotFound() {
        Response response = service.reply(user(99L), 11L, "Mine now");

        assertEquals(404, response.getStatusCode());
        assertNull(review.getHostReply());
        verify(reviews, never()).save(any());
    }

    @Test
    void emptyOrTooLongIsRefused() {
        assertEquals(400, service.reply(host, 11L, "   ").getStatusCode());
        assertEquals(400, service.reply(host, 11L, "x".repeat(HostReviewReplyService.MAX_LENGTH + 1)).getStatusCode());
        verify(reviews, never()).save(any());
    }

    @Test
    void ownerCanRemoveTheReply() {
        review.setHostReply("Old");
        review.setHostReplyAt(LocalDateTime.now());

        assertEquals(200, service.remove(host, 11L).getStatusCode());
        assertNull(review.getHostReply());
        assertNull(review.getHostReplyAt());
    }

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        user.setEmail("u" + id + "@example.com");
        return user;
    }
}
