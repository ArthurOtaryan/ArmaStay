package com.armastay.favorites;

import com.armastay.entity.ListingHonestyAspect;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import com.armastay.payment.MoneyCents;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * What has changed since a listing was saved (FAV-3): pure code over the snapshot and the current data, no model.
 * Only news that helps to decide: a lower price, a new honesty flag, a new confirmation. A higher price is not
 * announced (the card shows the current price). The rows must come from a published report.
 */
public final class FavoriteChanges {

    /** Snapshot value of an aspect guests saw as contradicted; other values are claim statuses. */
    public static final String FLAG = "FLAG";

    public enum Kind { FLAG, CONFIRMED }

    /** @param count / total guests who disagree (FLAG) or agree (CONFIRMED), out of those who wrote about it */
    public record HonestyChange(Kind kind, HonestyAspect aspect, int count, int total) {
    }

    /** @param priceDrop in money units, two decimals; null when the price is not lower */
    public record Changes(BigDecimal priceDrop, List<HonestyChange> honesty) {
        public static final Changes NONE = new Changes(null, List.of());
    }

    private FavoriteChanges() {
    }

    /** What a guest sees of these rows, as stored in favorites.saved_aspects. */
    public static Map<String, String> snapshot(Collection<ListingHonestyAspect> published) {
        return published.stream().collect(Collectors.toMap(row -> row.getAspect().name(), FavoriteChanges::visible,
                (a, b) -> a, TreeMap::new));
    }

    private static String visible(ListingHonestyAspect row) {
        return row.isGuestFlag() ? FLAG : row.getStatus().name();
    }

    public static Changes between(BigDecimal savedPrice, Map<String, String> savedAspects,
                                  BigDecimal currentPrice, Collection<ListingHonestyAspect> published) {
        BigDecimal drop = null;
        if (savedPrice != null && currentPrice != null) {
            long cents = MoneyCents.fromMajor(savedPrice) - MoneyCents.fromMajor(currentPrice);
            drop = cents > 0 ? BigDecimal.valueOf(cents, 2) : null;
        }
        Map<String, String> before = savedAspects == null ? Map.of() : savedAspects;
        List<HonestyChange> honesty = new ArrayList<>();
        published.stream().sorted(Comparator.comparing(ListingHonestyAspect::getAspect)).forEach(row -> {
            String was = before.get(row.getAspect().name());
            int total = row.getSupporting() + row.getContradicting();
            if (row.isGuestFlag() && !FLAG.equals(was)) {
                honesty.add(new HonestyChange(Kind.FLAG, row.getAspect(), row.getContradicting(), total));
            } else if (!row.isGuestFlag() && row.getStatus() == ClaimStatus.CONFIRMED && !ClaimStatus.CONFIRMED.name().equals(was)) {
                honesty.add(new HonestyChange(Kind.CONFIRMED, row.getAspect(), row.getSupporting(), total));
            }
        });
        // Warnings first: they matter more for the decision.
        honesty.sort(Comparator.comparing(HonestyChange::kind));
        return new Changes(drop, List.copyOf(honesty));
    }
}
