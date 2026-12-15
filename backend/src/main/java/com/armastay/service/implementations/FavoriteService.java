package com.armastay.service.implementations;

import com.armastay.dto.FavoriteDTO;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.entity.Favorite;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingHonestyAspect;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.favorites.FavoriteChanges;
import com.armastay.favorites.FavoriteTexts;
import com.armastay.repository.FavoriteRepository;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.interfaces.IFavoriteService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Saved listings (07f). Each list is built with a fixed number of queries, whatever its length. */
@Service
public class FavoriteService implements IFavoriteService {

    static final int MAX_NOTE = 200;

    private final FavoriteRepository favoriteRepository;
    private final RoomRepository roomRepository;
    private final ListingHonestyAspectRepository aspectRepository;
    private final ListingHonestyReportRepository reportRepository;
    private final Clock clock;
    private final boolean enabled;
    private final int maxPerUser;

    public FavoriteService(FavoriteRepository favoriteRepository, RoomRepository roomRepository,
                           ListingHonestyAspectRepository aspectRepository, ListingHonestyReportRepository reportRepository,
                           Clock clock, @Value("${favorites.enabled:true}") boolean enabled,
                           @Value("${favorites.max-per-user:300}") int maxPerUser) {
        this.favoriteRepository = favoriteRepository;
        this.roomRepository = roomRepository;
        this.aspectRepository = aspectRepository;
        this.reportRepository = reportRepository;
        this.clock = clock;
        this.enabled = enabled;
        this.maxPerUser = maxPerUser;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    // No surrounding transaction: after a duplicate-key error the existing row is read in a new one.
    @Override
    public Response add(User user, Long roomId) {
        if (!enabled) {
            return off();
        }
        Optional<Favorite> existing = favoriteRepository.findByUserIdAndRoomId(user.getId(), roomId);
        if (existing.isPresent()) {
            return saved(existing.get());
        }
        Optional<Room> room = roomRepository.findById(roomId)
                .filter(found -> found.getModerationStatus() == RoomModerationStatus.APPROVED);
        if (room.isEmpty()) {
            return reply(404, "Room Not Found", null);
        }
        if (favoriteRepository.countByUserId(user.getId()) >= maxPerUser) {
            return reply(409, "At most " + maxPerUser + " listings can be saved", null);
        }
        Favorite favorite = new Favorite();
        favorite.setUserId(user.getId());
        favorite.setRoomId(roomId);
        favorite.setCreatedAt(LocalDateTime.now(clock));
        favorite.setSavedTitle(title(room.get()));
        favorite.setSavedCity(room.get().getCity());
        favorite.setSavedPhotoUrl(room.get().getRoomPhotoUrl());
        favorite.setSavedPrice(room.get().getRoomPrice());
        favorite.setSavedAspects(FavoriteChanges.snapshot(aspectRepository.findPublishedByRoomIds(List.of(roomId))));
        reportRepository.findById(roomId).filter(report -> report.getStatus() == HonestyReportStatus.PUBLISHED)
                .ifPresent(report -> favorite.setSavedHonestyIndex(report.getHonestyIndex()));
        try {
            return saved(favoriteRepository.saveAndFlush(favorite));
        } catch (DataIntegrityViolationException exception) {
            // Two clicks at once: the other request has already saved it.
            return favoriteRepository.findByUserIdAndRoomId(user.getId(), roomId).map(FavoriteService::saved)
                    .orElseGet(() -> reply(404, "Room Not Found", null));
        }
    }

    @Override
    public Response remove(User user, Long roomId) {
        if (!enabled) {
            return off();
        }
        favoriteRepository.deleteByUserIdAndRoomId(user.getId(), roomId);
        return reply(200, "successful", Map.of("roomId", roomId, "isFavorite", false));
    }

    @Override
    public Response removeEntry(User user, Long favoriteId) {
        if (!enabled) {
            return off();
        }
        Optional<Favorite> favorite = favoriteRepository.findByIdAndUserId(favoriteId, user.getId());
        if (favorite.isEmpty()) {
            return reply(404, "Favorite not found", null);
        }
        favoriteRepository.delete(favorite.get());
        return reply(200, "successful", null);
    }

    @Override
    public Response updateNote(User user, Long roomId, String note) {
        if (!enabled) {
            return off();
        }
        String clean = note == null ? "" : note.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        if (clean.length() > MAX_NOTE) {
            return reply(400, "The note must not exceed " + MAX_NOTE + " characters", null);
        }
        Optional<Favorite> favorite = favoriteRepository.findByUserIdAndRoomId(user.getId(), roomId);
        if (favorite.isEmpty()) {
            return reply(404, "Favorite not found", null);
        }
        favorite.get().setNote(clean.isEmpty() ? null : clean);
        favoriteRepository.save(favorite.get());
        return reply(200, "successful", java.util.Collections.singletonMap("note", favorite.get().getNote()));
    }

    @Override
    public Response list(User user, String lang) {
        return enabled ? reply(200, "successful", cards(user, lang)) : off();
    }

    @Override
    public List<FavoriteDTO> cards(User user, String lang) {
        if (!enabled) {
            return List.of();
        }
        List<Favorite> favorites = favoriteRepository.findByUserIdOrderByCreatedAtDescIdDesc(user.getId());
        List<Long> roomIds = favorites.stream().map(Favorite::getRoomId).filter(Objects::nonNull).toList();
        Map<Long, Room> rooms = roomIds.isEmpty() ? Map.of() : roomRepository.findApprovedByIds(roomIds).stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        Set<Long> visible = rooms.keySet();
        Map<Long, List<ListingHonestyAspect>> aspects = visible.isEmpty() ? Map.of()
                : aspectRepository.findPublishedByRoomIds(visible).stream()
                .collect(Collectors.groupingBy(ListingHonestyAspect::getRoomId));
        Map<Long, ListingHonestyReport> reports = visible.isEmpty() ? Map.of()
                : reportRepository.findAllById(visible).stream()
                .filter(report -> report.getStatus() == HonestyReportStatus.PUBLISHED)
                .collect(Collectors.toMap(ListingHonestyReport::getRoomId, Function.identity()));
        return favorites.stream().map(favorite -> {
            Room room = favorite.getRoomId() == null ? null : rooms.get(favorite.getRoomId());
            return room == null ? unavailable(favorite)
                    : available(favorite, room, aspects.getOrDefault(room.getId(), List.of()), reports.get(room.getId()), lang);
        }).toList();
    }

    private static FavoriteDTO base(Favorite favorite) {
        FavoriteDTO card = new FavoriteDTO();
        card.setId(favorite.getId());
        card.setRoomId(favorite.getRoomId());
        card.setNote(favorite.getNote());
        card.setSavedAt(favorite.getCreatedAt());
        return card;
    }

    /** Deleted, rejected or in moderation: only the snapshot, so edits nobody has approved never leak. */
    private static FavoriteDTO unavailable(Favorite favorite) {
        FavoriteDTO card = base(favorite);
        card.setTitle(favorite.getSavedTitle());
        card.setCity(favorite.getSavedCity());
        card.setPhotoUrl(favorite.getSavedPhotoUrl());
        return card;
    }

    private static FavoriteDTO available(Favorite favorite, Room room, List<ListingHonestyAspect> aspects,
                                         ListingHonestyReport report, String lang) {
        FavoriteChanges.Changes changes = FavoriteChanges.between(
                favorite.getSavedPrice(), favorite.getSavedAspects(), room.getRoomPrice(), aspects);
        FavoriteDTO card = base(favorite);
        card.setAvailable(true);
        card.setTitle(title(room));
        card.setCity(room.getCity());
        card.setPhotoUrl(room.getRoomPhotoUrl());
        card.setRoomType(room.getRoomType());
        card.setPropertyKind(room.getPropertyKind());
        card.setApartmentRooms(room.getApartmentRooms());
        card.setPrice(room.getRoomPrice());
        card.setAvgRating(room.getReviewCount() > 0 ? room.getAvgRating() : null);
        card.setReviewCount((long) room.getReviewCount());
        card.setHonestyIndex(report == null ? null : report.getHonestyIndex());
        card.setSavedPrice(favorite.getSavedPrice());
        card.setSavedHonestyIndex(favorite.getSavedHonestyIndex());
        card.setPriceDrop(changes.priceDrop());
        card.setChanges(changes.honesty().stream()
                .map(change -> new FavoriteDTO.Change(change.kind().name(), change.aspect().name(), FavoriteTexts.change(change, lang)))
                .toList());
        return card;
    }

    @Override
    public void markFavorites(List<RoomDTO> rooms) {
        if (!enabled || rooms == null || rooms.isEmpty()) {
            return;
        }
        List<Long> ids = rooms.stream().map(RoomDTO::getId).filter(Objects::nonNull).toList();
        Set<Long> saved = currentEmail().filter(email -> !ids.isEmpty())
                .map(email -> favoriteRepository.findSavedRoomIds(email, ids)).orElse(Set.of());
        rooms.forEach(room -> room.setFavorite(saved.contains(room.getId())));
    }

    private static Optional<String> currentEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken
                ? Optional.empty() : Optional.ofNullable(authentication.getName());
    }

    private static String title(Room room) {
        return room.getHotelName() == null || room.getHotelName().isBlank() ? room.getRoomType() : room.getHotelName();
    }

    private static Response saved(Favorite favorite) {
        return reply(200, "successful", Map.of("id", favorite.getId(), "roomId", favorite.getRoomId(), "isFavorite", true));
    }

    private static Response off() {
        return reply(404, "Favorites are turned off", null);
    }

    private static Response reply(int status, String message, Object data) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        response.setData(data);
        return response;
    }
}
