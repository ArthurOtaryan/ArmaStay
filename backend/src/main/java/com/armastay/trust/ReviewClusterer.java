package com.armastay.trust;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Groups the reviews of one listing that are not independent (TRU-3). Two reviews are linked when the stays behind
 * them share
 * <ul>
 *   <li>the card, or</li>
 *   <li>the device — only a rare one: the hash is a browser string and a language, and a popular phone with the same
 *       language is shared by many unrelated guests, or</li>
 *   <li>the IP address <b>and</b> the dates overlap (one company travelling together).</li>
 * </ul>
 * Links are transitive. Missing signals never link anything. Pure code, no database.
 */
@Component
public class ReviewClusterer {

    /** What is known about the stay behind one review; any field may be null. */
    public record Stay(Long reviewId, String card, String device, String ip, LocalDate checkIn, LocalDate checkOut) {
    }

    /**
     * @param commonDevices device hashes used by too many accounts of the platform to mean anything
     * @return review id → cluster id (the smallest review id of its group)
     */
    public Map<Long, Long> clusters(List<Stay> stays, Set<String> commonDevices) {
        Map<Long, Long> parent = new HashMap<>();
        stays.forEach(stay -> parent.put(stay.reviewId(), stay.reviewId()));
        for (int i = 0; i < stays.size(); i++) {
            for (int j = i + 1; j < stays.size(); j++) {
                if (linked(stays.get(i), stays.get(j), commonDevices)) {
                    Long a = root(parent, stays.get(i).reviewId());
                    Long b = root(parent, stays.get(j).reviewId());
                    if (!a.equals(b)) {
                        parent.put(Math.max(a, b), Math.min(a, b));
                    }
                }
            }
        }
        Map<Long, Long> clusters = new HashMap<>();
        parent.keySet().forEach(id -> clusters.put(id, root(parent, id)));
        return clusters;
    }

    static boolean linked(Stay a, Stay b, Set<String> commonDevices) {
        if (same(a.card(), b.card())) {
            return true;
        }
        if (same(a.device(), b.device()) && !commonDevices.contains(a.device())) {
            return true;
        }
        return same(a.ip(), b.ip()) && overlap(a, b);
    }

    private static boolean same(String a, String b) {
        return a != null && !a.isBlank() && a.equals(b);
    }

    private static boolean overlap(Stay a, Stay b) {
        return a.checkIn() != null && a.checkOut() != null && b.checkIn() != null && b.checkOut() != null
                && a.checkIn().isBefore(b.checkOut()) && b.checkIn().isBefore(a.checkOut());
    }

    private static Long root(Map<Long, Long> parent, Long id) {
        Long current = id;
        while (!parent.get(current).equals(current)) {
            current = parent.get(current);
        }
        return current;
    }
}
