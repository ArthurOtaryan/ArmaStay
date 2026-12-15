package com.armastay.service.interfaces;

import com.armastay.dto.Response;
import com.armastay.entity.User;

/** Review trust as controllers use it: host disputes, admin queue and decisions (TRU-4). */
public interface IReviewTrustService {

    /** Own listing: the wave notice, reviews behind the flags and the state of disputes. Never weights or reasons. */
    Response hostView(User landlord, Long roomId, String lang);

    /** Opens a dispute (404 foreign listing or review, 409 not part of a flag / already disputed, 429 monthly limit). */
    Response dispute(User landlord, Long roomId, Long reviewId, String text);

    /** Open waves and disputes with a summary of the signals (never the hashes). */
    Response adminQueue(String lang);

    /** Weight and flags of every review of one listing. */
    Response adminRoom(Long roomId);

    /** Does this review count in the honesty check? A reason is required; the journal keeps every decision. */
    Response decide(User admin, Long reviewId, Boolean counts, String reason);

    /** The wave was checked: its reviews vote again like any other. */
    Response closeBurst(User admin, Long roomId, String note);
}
