package com.armastay.honesty;

import com.armastay.entity.MentionStance;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps a review mention only if its aspect and stance are known and its quote is really in the review.
 * One mention per aspect per review (one guest, one vote): a second mention of the same aspect is merged into the
 * first and counted in {@code merged}, not as dropped. Invalid items are counted by reason.
 */
@Component
public class MentionValidator {

    public static final String UNKNOWN_ASPECT = "unknown_aspect";
    public static final String UNKNOWN_STANCE = "unknown_stance";
    public static final String QUOTE_NOT_IN_TEXT = "quote_not_in_text";
    public static final String EMPTY = "empty";
    private static final int MAX_QUOTE_CHARS = 500;

    public record RawMention(String aspect, String stance, String quote) {
    }

    public record ValidMention(HonestyAspect aspect, MentionStance stance, String quote) {
    }

    /** dropped: invalid items by reason; merged: valid repeats of an aspect already kept for this review. */
    public record Result(List<ValidMention> mentions, Map<String, Integer> dropped, int merged) {
        public int droppedTotal() {
            return dropped.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    public Result validate(List<RawMention> raw, String reviewText) {
        List<ValidMention> accepted = new ArrayList<>();
        Map<String, Integer> dropped = new LinkedHashMap<>();
        Set<HonestyAspect> seen = EnumSet.noneOf(HonestyAspect.class);
        int merged = 0;
        for (RawMention mention : raw == null ? List.<RawMention>of() : raw) {
            if (mention == null || mention.quote() == null || mention.quote().isBlank()) {
                dropped.merge(EMPTY, 1, Integer::sum);
                continue;
            }
            Optional<HonestyAspect> aspect = HonestyAspect.parse(mention.aspect());
            if (aspect.isEmpty()) {
                dropped.merge(UNKNOWN_ASPECT, 1, Integer::sum);
                continue;
            }
            Optional<MentionStance> stance = stance(mention.stance());
            if (stance.isEmpty()) {
                dropped.merge(UNKNOWN_STANCE, 1, Integer::sum);
                continue;
            }
            if (!HonestyText.isQuoteOf(mention.quote(), reviewText)) {
                dropped.merge(QUOTE_NOT_IN_TEXT, 1, Integer::sum);
                continue;
            }
            if (!seen.add(aspect.get())) {
                merged++;
                continue;
            }
            String quote = mention.quote().trim();
            accepted.add(new ValidMention(aspect.get(), stance.get(), quote.length() > MAX_QUOTE_CHARS ? quote.substring(0, MAX_QUOTE_CHARS) : quote));
        }
        return new Result(List.copyOf(accepted), dropped, merged);
    }

    private static Optional<MentionStance> stance(String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(MentionStance.valueOf(value.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
