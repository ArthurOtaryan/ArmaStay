package com.armastay.service.interfaces;

import com.armastay.dto.Response;
import com.armastay.entity.User;

import java.util.Map;
import java.util.Optional;

/** Listing honesty as the controllers use it: who sees what, host replies, admin moderation. */
public interface IHonestyService {

    /** Published part only (guests); empty when there is nothing to show. */
    Optional<Map<String, Object>> guestView(Long roomId, String lang);

    /**
     * Numbers of the published report for the chat (CON-3): honestyIndex, confirmed and visible contradicted aspects,
     * at most one quote per contradiction. Empty when guests see no report.
     */
    Optional<Map<String, Object>> publishedEvidence(Long roomId);

    /** The owner's full report, drafts included (404 / 403 for a missing or foreign listing). */
    Response hostView(User landlord, Long roomId, String lang);

    /** Public reply of the host to a promised aspect (≤ 300 characters, plain text). */
    Response hostReply(User landlord, Long roomId, String aspect, String text);

    /** Admin: hide a flag as a false alarm; a reason is required. */
    Response dismiss(Long adminUserId, Long roomId, String aspect, String reason);

    /** Admin moderation of the host's reply: removes it from what guests see (kept in the history). */
    Response removeReply(Long adminUserId, Long roomId, String aspect);

    /** Admin list of reports, optionally of one status. */
    Response adminList(String status, String lang);
}
