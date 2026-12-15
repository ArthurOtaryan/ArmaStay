package com.armastay.service.interfaces;

import com.armastay.dto.AmenityDTO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Amenities of listings (AMN): reading for cards and pages, replacing the host's ticks, the moderation diff. */
public interface IAmenityService {

    /** Ticked amenities of one listing, in catalog order; codes no longer in the catalog are skipped. */
    List<AmenityDTO> forRoom(Long roomId);

    /** The same for a page of listings in one query (search cards). Missing ids map to an empty list. */
    Map<Long, List<AmenityDTO>> forRooms(Collection<Long> roomIds);

    /** Replaces the ticks with {@code selection} (code → detail, already validated). True when anything changed. */
    boolean replace(Long roomId, Map<String, String> selection);

    /** After an approval: the current ticks become the approved snapshot. */
    void snapshotApproved(Long roomId);

    /** What changed since the last approval: added / removed / changed (detail), with labels in {@code lang}. */
    Map<String, Object> changesSinceApproval(Long roomId, String lang);
}
