package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.reviews.ReviewSummaryService;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Chat tool: a listing's score, its review summary (if one exists) and the latest few comments.
 * Only approved listings; comments are guest text and the system prompt treats them as data.
 */
@Component
public class GetRoomReviewsTool implements AiTool {

    static final int RECENT = 5;
    private static final int MAX_COMMENT = 240;

    private final RoomRepository roomRepository;
    private final ReviewRepository reviewRepository;
    private final ReviewSummaryService reviewSummaryService;

    public GetRoomReviewsTool(RoomRepository roomRepository, ReviewRepository reviewRepository, ReviewSummaryService reviewSummaryService) {
        this.roomRepository = roomRepository;
        this.reviewRepository = reviewRepository;
        this.reviewSummaryService = reviewSummaryService;
    }

    @Override
    public String getName() {
        return AiToolNames.GET_ROOM_REVIEWS;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        Long roomId = roomId(arguments.get("roomId"));
        if (roomId == null) {
            return AiToolResult.failure(getName(), "roomId is required");
        }
        Optional<Room> room = roomRepository.findById(roomId)
                .filter(found -> found.getModerationStatus() == RoomModerationStatus.APPROVED);
        if (room.isEmpty()) {
            return AiToolResult.failure(getName(), "Room not found", "NOT_FOUND");
        }
        List<Map<String, Object>> recent = reviewRepository.findByRoomId(roomId).stream()
                .filter(review -> review.getComment() != null && !review.getComment().isBlank())
                .sorted(Comparator.comparing(Review::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(RECENT)
                .map(review -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("rating", review.getRating());
                    String comment = review.getComment().replaceAll("\\s+", " ").trim();
                    row.put("comment", comment.length() > MAX_COMMENT ? comment.substring(0, MAX_COMMENT) + "…" : comment);
                    return row;
                })
                .toList();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("roomId", roomId);
        data.put("hotelName", room.get().getHotelName());
        data.put("avgRating", room.get().getAvgRating());
        data.put("reviewCount", room.get().getReviewCount());
        reviewSummaryService.view(roomId, String.valueOf(arguments.getOrDefault("lang", "en"))).ifPresent(summary -> {
            data.put("praised", summary.get("praised"));
            data.put("complaints", summary.get("complaints"));
        });
        data.put("recentReviews", recent);
        data.put("pagePath", RoomChatLinkAppender.pagePath(roomId));
        return AiToolResult.success(getName(), "successful", data);
    }

    private static Long roomId(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(value.toString().replaceAll("\\.0+$", "").trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
