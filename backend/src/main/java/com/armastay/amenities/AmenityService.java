package com.armastay.amenities;

import com.armastay.dto.AmenityDTO;
import com.armastay.entity.ApprovedRoomAmenity;
import com.armastay.entity.RoomAmenity;
import com.armastay.repository.ApprovedRoomAmenityRepository;
import com.armastay.repository.RoomAmenityRepository;
import com.armastay.service.interfaces.IAmenityService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Stored amenity ticks of listings. Validation of codes and details is in {@link AmenityCatalog}. */
@Service
public class AmenityService implements IAmenityService {

    private final RoomAmenityRepository amenityRepository;
    private final ApprovedRoomAmenityRepository approvedRepository;
    private final AmenityCatalog catalog;

    public AmenityService(RoomAmenityRepository amenityRepository, ApprovedRoomAmenityRepository approvedRepository,
                          AmenityCatalog catalog) {
        this.amenityRepository = amenityRepository;
        this.approvedRepository = approvedRepository;
        this.catalog = catalog;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AmenityDTO> forRoom(Long roomId) {
        if (roomId == null) {
            return List.of();
        }
        return ordered(toMap(amenityRepository.findByRoomId(roomId)));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, List<AmenityDTO>> forRooms(Collection<Long> roomIds) {
        Map<Long, List<AmenityDTO>> result = new HashMap<>();
        if (roomIds == null || roomIds.isEmpty()) {
            return result;
        }
        Map<Long, Map<String, String>> byRoom = new HashMap<>();
        for (RoomAmenity amenity : amenityRepository.findByRoomIdIn(roomIds)) {
            byRoom.computeIfAbsent(amenity.getRoomId(), key -> new HashMap<>()).put(amenity.getCode(), amenity.getDetail());
        }
        roomIds.forEach(id -> result.put(id, ordered(byRoom.getOrDefault(id, Map.of()))));
        return result;
    }

    @Override
    @Transactional
    public boolean replace(Long roomId, Map<String, String> selection) {
        List<RoomAmenity> rows = amenityRepository.findByRoomId(roomId);
        Map<String, String> wanted = new HashMap<>();
        if (selection != null) {
            // A blank detail is no detail.
            selection.forEach((code, detail) -> wanted.put(code, detail == null || detail.isBlank() ? null : detail.trim()));
        }
        if (toMap(rows).equals(wanted)) {
            return false;
        }
        // Row by row (not a bulk delete): the loaded rows stay in step with the persistence context.
        Map<String, RoomAmenity> existing = new HashMap<>();
        for (RoomAmenity row : rows) {
            if (!wanted.containsKey(row.getCode())) {
                amenityRepository.delete(row);
            } else {
                existing.put(row.getCode(), row);
            }
        }
        wanted.forEach((code, detail) -> {
            RoomAmenity row = existing.get(code);
            if (row == null) {
                amenityRepository.save(new RoomAmenity(roomId, code, detail));
            } else if (!Objects.equals(row.getDetail(), detail)) {
                row.setDetail(detail);
                amenityRepository.save(row);
            }
        });
        return true;
    }

    @Override
    @Transactional
    public void snapshotApproved(Long roomId) {
        approvedRepository.deleteByRoomId(roomId);
        approvedRepository.flush();
        amenityRepository.findByRoomId(roomId).forEach(amenity ->
                approvedRepository.save(new ApprovedRoomAmenity(roomId, amenity.getCode(), amenity.getDetail())));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> changesSinceApproval(Long roomId, String lang) {
        Map<String, String> now = toMap(amenityRepository.findByRoomId(roomId));
        Map<String, String> before = new HashMap<>();
        approvedRepository.findByRoomId(roomId).forEach(amenity -> before.put(amenity.getCode(), amenity.getDetail()));
        return diff(catalog, before, now, lang);
    }

    /** Pure diff in catalog order; codes that left the catalog are ignored on both sides. */
    static Map<String, Object> diff(AmenityCatalog catalog, Map<String, String> before, Map<String, String> now, String lang) {
        List<Map<String, Object>> added = new ArrayList<>();
        List<Map<String, Object>> removed = new ArrayList<>();
        List<Map<String, Object>> changed = new ArrayList<>();
        for (AmenityCatalog.Amenity amenity : catalog.all()) {
            boolean had = before.containsKey(amenity.code());
            boolean has = now.containsKey(amenity.code());
            if (has && !had) {
                added.add(row(amenity, now.get(amenity.code()), lang));
            } else if (had && !has) {
                removed.add(row(amenity, before.get(amenity.code()), lang));
            } else if (has && !Objects.equals(before.get(amenity.code()), now.get(amenity.code()))) {
                Map<String, Object> row = row(amenity, now.get(amenity.code()), lang);
                row.put("fromDetail", before.get(amenity.code()));
                row.put("fromDetailText", amenity.detailText(before.get(amenity.code()), lang));
                changed.add(row);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("added", added);
        result.put("removed", removed);
        result.put("changed", changed);
        result.put("hasChanges", !(added.isEmpty() && removed.isEmpty() && changed.isEmpty()));
        return result;
    }

    private static Map<String, Object> row(AmenityCatalog.Amenity amenity, String detail, String lang) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", amenity.code());
        row.put("label", amenity.label(lang));
        row.put("icon", amenity.icon());
        row.put("detail", detail);
        row.put("detailText", amenity.detailText(detail, lang));
        return row;
    }

    private static Map<String, String> toMap(List<RoomAmenity> rows) {
        Map<String, String> map = new HashMap<>();
        rows.forEach(row -> map.put(row.getCode(), row.getDetail()));
        return map;
    }

    private List<AmenityDTO> ordered(Map<String, String> ticks) {
        List<AmenityDTO> list = new ArrayList<>();
        for (AmenityCatalog.Amenity amenity : catalog.all()) {
            if (ticks.containsKey(amenity.code())) {
                list.add(new AmenityDTO(amenity.code(), ticks.get(amenity.code())));
            }
        }
        return list;
    }
}
