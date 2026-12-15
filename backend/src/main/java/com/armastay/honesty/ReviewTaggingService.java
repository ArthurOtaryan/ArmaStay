package com.armastay.honesty;

import com.armastay.entity.Review;
import com.armastay.entity.ReviewAspectMention;
import com.armastay.entity.ReviewTaggingState;
import com.armastay.repository.ReviewAspectMentionRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.ReviewTaggingStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tags the reviews of one listing. A review is sent to the model only when its text (rating + comment) has a
 * hash not seen before; tagged texts are skipped, so a recompute after a new review costs one model call.
 * Calls are spaced by {@code delayMs} for free provider tiers.
 */
@Service
public class ReviewTaggingService {

    /** Counters of one batch: model calls made, reviews skipped as already tagged, provider failures, drops. */
    public record BatchResult(int tagged, int cached, int failed, int mentions, Map<String, Integer> dropped) {
    }

    private final ReviewRepository reviewRepository;
    private final ReviewAspectMentionRepository mentionRepository;
    private final ReviewTaggingStateRepository stateRepository;
    private final ListingClaimService claimService;
    private final ReviewAspectTagger tagger;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public ReviewTaggingService(ReviewRepository reviewRepository, ReviewAspectMentionRepository mentionRepository,
                                ReviewTaggingStateRepository stateRepository, ListingClaimService claimService,
                                ReviewAspectTagger tagger, PlatformTransactionManager transactionManager, Clock clock) {
        this.reviewRepository = reviewRepository;
        this.mentionRepository = mentionRepository;
        this.stateRepository = stateRepository;
        this.claimService = claimService;
        this.tagger = tagger;
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** Text identity of a review for the tag-once cache. */
    static String reviewHash(Review review) {
        return HonestyText.sha256(review.getRating() + "|" + (review.getComment() == null ? "" : review.getComment().trim()));
    }

    /** Ticked amenities as extra context for the tagger (AMN-6); optional for hand-built tests. */
    private AmenityPromises amenityPromises;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setAmenityPromises(AmenityPromises amenityPromises) {
        this.amenityPromises = amenityPromises;
    }

    public BatchResult tagRoom(Long roomId, long delayMs) {
        List<ReviewAspectTagger.PromiseHint> promises = new java.util.ArrayList<>(claimService.claims(roomId).stream()
                .map(claim -> new ReviewAspectTagger.PromiseHint(claim.getAspect(), claim.getClaimText()))
                .toList());
        if (amenityPromises != null) {
            // Context only: the tagger tags every aspect anyway; this tells it what the host ticked.
            amenityPromises.claims(roomId).forEach(claim -> promises.add(new ReviewAspectTagger.PromiseHint(claim.aspect(), claim.claimText())));
        }
        Map<Long, ReviewTaggingState> states = stateRepository.findByRoomId(roomId).stream()
                .collect(Collectors.toMap(ReviewTaggingState::getReviewId, Function.identity()));
        int tagged = 0;
        int cached = 0;
        int failed = 0;
        int mentions = 0;
        Map<String, Integer> dropped = new LinkedHashMap<>();
        boolean calledModel = false;
        for (Review review : reviewRepository.findByRoomId(roomId)) {
            if (review.getComment() == null || review.getComment().isBlank()) {
                forget(review.getId(), states.containsKey(review.getId()));
                continue;
            }
            String hash = reviewHash(review);
            ReviewTaggingState state = states.get(review.getId());
            if (state != null && hash.equals(state.getReviewHash())) {
                cached++;
                continue;
            }
            if (calledModel) {
                pause(delayMs);
            }
            calledModel = true;
            Optional<ReviewAspectTagger.Tagging> tagging = tagger.tag(review.getRating() == null ? 3 : review.getRating(),
                    review.getComment(), promises);
            if (tagging.isEmpty()) {
                failed++;
                continue;
            }
            store(roomId, review.getId(), hash, tagging.get());
            tagged++;
            mentions += tagging.get().mentions().size();
            tagging.get().dropped().forEach((reason, count) -> dropped.merge(reason, count, Integer::sum));
        }
        return new BatchResult(tagged, cached, failed, mentions, dropped);
    }

    /** Replaces the review's mentions and marks its text as tagged, in one transaction. */
    void store(Long roomId, Long reviewId, String hash, ReviewAspectTagger.Tagging tagging) {
        transactions.executeWithoutResult(status -> {
            mentionRepository.deleteByReviewId(reviewId);
            for (MentionValidator.ValidMention valid : tagging.mentions()) {
                ReviewAspectMention mention = new ReviewAspectMention();
                mention.setReviewId(reviewId);
                mention.setRoomId(roomId);
                mention.setAspect(valid.aspect());
                mention.setStance(valid.stance());
                mention.setQuote(valid.quote());
                mention.setReviewHash(hash);
                mention.setModel(tagging.model());
                mentionRepository.save(mention);
            }
            ReviewTaggingState state = stateRepository.findById(reviewId).orElseGet(ReviewTaggingState::new);
            state.setReviewId(reviewId);
            state.setRoomId(roomId);
            state.setReviewHash(hash);
            state.setMentionCount(tagging.mentions().size());
            state.setModel(tagging.model());
            state.setTaggedAt(LocalDateTime.now(clock));
            stateRepository.save(state);
        });
    }

    /** The comment was removed: nothing left to tag. */
    private void forget(Long reviewId, boolean hadState) {
        if (!hadState) {
            return;
        }
        transactions.executeWithoutResult(status -> {
            mentionRepository.deleteByReviewId(reviewId);
            stateRepository.deleteById(reviewId);
        });
    }

    private static void pause(long delayMs) {
        if (delayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
