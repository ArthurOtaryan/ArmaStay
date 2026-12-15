package com.armastay.honesty;

import com.armastay.dto.Response;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The whole honesty pipeline on pasted text, nothing stored: description → promises, each review → tags,
 * aggregation → report. For admins (checking a text, the demo) and for the HON-9 experiment, which needs
 * call counts, time and validator drops per listing.
 */
@Service
public class HonestyPreviewService {

    static final int MAX_REVIEWS = 30;
    static final int MAX_DESCRIPTION = 6000;

    /** One pasted review; date null = today. */
    public record PreviewReview(Integer rating, String text, LocalDate date) {
    }

    private final ClaimExtractor claimExtractor;
    private final ReviewAspectTagger tagger;
    private final HonestyAggregator aggregator;
    private final Clock clock;

    public HonestyPreviewService(ClaimExtractor claimExtractor, ReviewAspectTagger tagger, HonestyAggregator aggregator, Clock clock) {
        this.claimExtractor = claimExtractor;
        this.tagger = tagger;
        this.aggregator = aggregator;
        this.clock = clock;
    }

    public Response preview(String description, List<PreviewReview> reviews, String lang) {
        if (description == null || description.isBlank()) {
            return error(400, "Description is required");
        }
        if (description.length() > MAX_DESCRIPTION) {
            return error(400, "Description is longer than " + MAX_DESCRIPTION + " characters");
        }
        List<PreviewReview> given = reviews == null ? List.of() : reviews;
        if (given.size() > MAX_REVIEWS) {
            return error(400, "At most " + MAX_REVIEWS + " reviews");
        }
        long started = System.nanoTime();
        int calls = 1;
        Optional<ClaimExtractor.Extraction> extraction = claimExtractor.extract(description);
        if (extraction.isEmpty()) {
            return providerUnavailable();
        }
        List<ReviewAspectTagger.PromiseHint> hints = extraction.get().claims().stream()
                .map(claim -> new ReviewAspectTagger.PromiseHint(claim.aspect(), claim.claim()))
                .toList();
        LocalDate today = LocalDate.now(clock);
        List<HonestyAggregator.Mention> mentions = new ArrayList<>();
        Map<String, Integer> droppedMentions = new LinkedHashMap<>();
        int mentionsReturned = 0;
        for (int index = 0; index < given.size(); index++) {
            PreviewReview review = given.get(index);
            if (review == null || review.text() == null || review.text().isBlank()) {
                continue;
            }
            int rating = review.rating() == null ? 3 : Math.max(1, Math.min(5, review.rating()));
            calls++;
            Optional<ReviewAspectTagger.Tagging> tagging = tagger.tag(rating, review.text(), hints);
            if (tagging.isEmpty()) {
                return providerUnavailable();
            }
            mentionsReturned += tagging.get().returned();
            tagging.get().dropped().forEach((reason, count) -> droppedMentions.merge(reason, count, Integer::sum));
            LocalDate date = review.date() == null ? today : review.date();
            long reviewId = index + 1L;
            tagging.get().mentions().forEach(mention -> mentions.add(
                    new HonestyAggregator.Mention(reviewId, mention.aspect(), mention.stance(), mention.quote(), date)));
        }
        HonestyAggregator.Report report = aggregator.aggregate(
                extraction.get().claims().stream()
                        .map(claim -> new HonestyAggregator.Claim(claim.aspect(), claim.claim(), claim.quote()))
                        .toList(),
                mentions, List.of(), today);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("honestyIndex", report.honestyIndex());
        data.put("claims", HonestyReportService.claimRows(report.claims(), lang));
        data.put("guestsOftenMention", HonestyReportService.unpromisedRows(report.unpromised(), lang));
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("llmCalls", calls);
        stats.put("ms", (System.nanoTime() - started) / 1_000_000);
        stats.put("claimsReturned", extraction.get().returned());
        stats.put("claimsDropped", extraction.get().dropped());
        stats.put("mentionsReturned", mentionsReturned);
        stats.put("mentionsDropped", droppedMentions);
        stats.put("model", extraction.get().model());
        data.put("stats", stats);
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(data);
        return response;
    }

    private static Response providerUnavailable() {
        return error(503, "The AI provider is not available, so the text could not be checked");
    }

    private static Response error(int status, String message) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        return response;
    }
}
