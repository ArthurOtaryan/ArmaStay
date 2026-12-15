package com.armastay.service.interfaces;

import com.armastay.dto.FavoriteDTO;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.entity.User;

import java.util.List;

/** Saved listings. The user always comes from the sign-in, never from a request parameter or a model argument. */
public interface IFavoriteService {

    boolean isEnabled();

    /** Idempotent: a repeat neither duplicates nor renews the snapshot. 404 for a listing guests cannot see. */
    Response add(User user, Long roomId);

    /** Idempotent. */
    Response remove(User user, Long roomId);

    /** Removes an entry by its own id (the listing may be deleted); someone else's entry is 404. */
    Response removeEntry(User user, Long favoriteId);

    /** Note up to 200 characters; blank removes it. 404 when the listing is not in this user's favorites. */
    Response updateNote(User user, Long roomId, String note);

    Response list(User user, String lang);

    /** The same cards for the chat, newest first. */
    List<FavoriteDTO> cards(User user, String lang);

    /** Sets isFavorite on the cards: one query for a signed-in user, none for a visitor; nothing when switched off. */
    void markFavorites(List<RoomDTO> rooms);
}
