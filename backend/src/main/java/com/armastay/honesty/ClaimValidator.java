package com.armastay.honesty;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps a model claim only if its aspect is on the list and its quote is really in the description.
 * One claim per aspect: a second claim of the same aspect is merged into the first (the first wording wins) and
 * counted in {@code merged}, not as dropped. Everything dropped (invalid) is counted by reason, for the experiment's
 * "dropped by validator" share.
 */
@Component
public class ClaimValidator {

    public static final String UNKNOWN_ASPECT = "unknown_aspect";
    public static final String QUOTE_NOT_IN_TEXT = "quote_not_in_text";
    public static final String EMPTY = "empty";
    public static final String OVER_LIMIT = "over_limit";
    private static final int MAX_CLAIM_CHARS = 300;
    private static final int MAX_QUOTE_CHARS = 500;

    /** One claim as the model returned it, before any check. */
    public record RawClaim(String aspect, String claim, String quote) {
    }

    /** A claim that passed: known aspect, quote found in the description. */
    public record ValidClaim(HonestyAspect aspect, String claim, String quote) {
    }

    /** dropped: invalid items by reason; merged: valid duplicates of an aspect already kept. */
    public record Result(List<ValidClaim> claims, Map<String, Integer> dropped, int merged) {
        public int droppedTotal() {
            return dropped.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    private final int maxClaims;

    public ClaimValidator(@Value("${honesty.max-claims:10}") int maxClaims) {
        this.maxClaims = maxClaims;
    }

    public Result validate(List<RawClaim> raw, String description) {
        List<ValidClaim> accepted = new ArrayList<>();
        Map<String, Integer> dropped = new LinkedHashMap<>();
        Set<HonestyAspect> seen = EnumSet.noneOf(HonestyAspect.class);
        int merged = 0;
        for (RawClaim claim : raw == null ? List.<RawClaim>of() : raw) {
            if (claim == null || blank(claim.claim()) || blank(claim.quote())) {
                dropped.merge(EMPTY, 1, Integer::sum);
                continue;
            }
            var aspect = HonestyAspect.parse(claim.aspect());
            if (aspect.isEmpty()) {
                dropped.merge(UNKNOWN_ASPECT, 1, Integer::sum);
                continue;
            }
            if (!HonestyText.isQuoteOf(claim.quote(), description)) {
                dropped.merge(QUOTE_NOT_IN_TEXT, 1, Integer::sum);
                continue;
            }
            if (!seen.add(aspect.get())) {
                merged++;
                continue;
            }
            if (accepted.size() >= maxClaims) {
                dropped.merge(OVER_LIMIT, 1, Integer::sum);
                continue;
            }
            accepted.add(new ValidClaim(aspect.get(), cut(claim.claim().trim(), MAX_CLAIM_CHARS), cut(claim.quote().trim(), MAX_QUOTE_CHARS)));
        }
        return new Result(List.copyOf(accepted), dropped, merged);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
