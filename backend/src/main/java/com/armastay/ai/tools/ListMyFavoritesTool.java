package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.dto.FavoriteDTO;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.UserRepository;
import com.armastay.service.interfaces.IFavoriteService;
import com.armastay.service.interfaces.IRoomService;
import com.armastay.service.search.RoomSearchValidator;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Read-only chat tool (FAV-6): the favorites of the person whose conversation this is, optionally with "free on these
 * dates" from the ordinary availability search. The user comes from {@link ChatUserContext}; userId or email in the
 * arguments are ignored. Notes stay out: tool results become part of the history an external model reads.
 */
@Component
public class ListMyFavoritesTool implements AiTool {

    private final IFavoriteService favoriteService;
    private final UserRepository userRepository;
    private final IRoomService roomService;
    private final RoomSearchCriteriaMapper mapper;
    private final Clock clock;

    public ListMyFavoritesTool(IFavoriteService favoriteService, UserRepository userRepository, IRoomService roomService,
                               RoomSearchCriteriaMapper mapper, Clock clock) {
        this.favoriteService = favoriteService;
        this.userRepository = userRepository;
        this.roomService = roomService;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public String getName() {
        return AiToolNames.LIST_MY_FAVORITES;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        if (!favoriteService.isEnabled()) {
            return AiToolResult.failure(getName(), "Favorites are turned off", "DISABLED");
        }
        Optional<User> user = ChatUserContext.email().flatMap(userRepository::findByEmail);
        if (user.isEmpty()) {
            return AiToolResult.failure(getName(), "Only available in the user's own chat", "FORBIDDEN_TOOL");
        }
        LocalDate checkIn = mapper.readOptionalDate(arguments, "checkInDate");
        LocalDate checkOut = mapper.readOptionalDate(arguments, "checkOutDate");
        boolean dated = checkIn != null || checkOut != null;
        if (dated && (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn) || checkIn.isBefore(LocalDate.now(clock)))) {
            return AiToolResult.failure(getName(), "Give checkInDate and checkOutDate: future dates, checkOutDate after checkInDate");
        }
        List<FavoriteDTO> cards = favoriteService.cards(user.get(), String.valueOf(arguments.getOrDefault("lang", "en")));
        Set<Long> free;
        try {
            free = dated ? free(cards.stream().filter(FavoriteDTO::isAvailable).map(FavoriteDTO::getRoomId).toList(), checkIn, checkOut)
                    : Set.of();
        } catch (OurException exception) {
            return AiToolResult.failure(getName(), exception.getMessage());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FavoriteDTO card : cards) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("title", card.getTitle());
            row.put("city", card.getCity());
            row.put("available", card.isAvailable());
            if (card.isAvailable()) {
                row.put("roomId", card.getRoomId());
                row.put("roomPrice", card.getPrice());
                row.put("avgRating", card.getAvgRating());
                row.put("reviewCount", card.getReviewCount());
                row.put("priceDrop", card.getPriceDrop());
                row.put("changes", card.getChanges().stream().map(FavoriteDTO.Change::text).toList());
                row.put("pagePath", RoomChatLinkAppender.pagePath(card.getRoomId()));
                if (dated) {
                    row.put("freeOnDates", free.contains(card.getRoomId()));
                }
            }
            rows.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("favorites", rows);
        data.put("count", rows.size());
        if (dated) {
            data.put("checkInDate", checkIn.toString());
            data.put("checkOutDate", checkOut.toString());
        }
        return AiToolResult.success(getName(), "successful", data);
    }

    /** The ordinary search with its own availability rules, limited to these listings. */
    private Set<Long> free(List<Long> roomIds, LocalDate checkIn, LocalDate checkOut) {
        Set<Long> free = new HashSet<>();
        for (int from = 0; from < roomIds.size(); from += RoomSearchValidator.MAX_LIMIT) {
            RoomSearchCriteria criteria = new RoomSearchCriteria();
            criteria.setRoomIds(roomIds.subList(from, Math.min(roomIds.size(), from + RoomSearchValidator.MAX_LIMIT)));
            criteria.setCheckInDate(checkIn);
            criteria.setCheckOutDate(checkOut);
            criteria.setLimit(RoomSearchValidator.MAX_LIMIT);
            Response response = roomService.searchRooms(criteria);
            if (response.getStatusCode() != 200) {
                throw new OurException(response.getMessage());
            }
            response.getRoomList().stream().map(RoomDTO::getId).forEach(free::add);
        }
        return free;
    }
}
