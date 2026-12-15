package com.armastay.honesty;

import com.armastay.entity.ListingClaim;
import com.armastay.repository.ListingClaimRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Stored promises of a listing. The description is read by the model again only when its SHA-256 differs from
 * the one the stored claims came from (a host edit that passed moderation); otherwise the stored claims are used
 * and no model call is made.
 */
@Service
public class ListingClaimService {

    /** Outcome of a refresh: the claims now stored, and whether the model was called. */
    public record Refresh(List<ListingClaim> claims, boolean extracted, Map<String, Integer> dropped) {
    }

    private final ListingClaimRepository claimRepository;
    private final ClaimExtractor claimExtractor;
    private final boolean enabled;

    public ListingClaimService(ListingClaimRepository claimRepository, ClaimExtractor claimExtractor,
                               @Value("${honesty.enabled:true}") boolean enabled) {
        this.claimRepository = claimRepository;
        this.claimExtractor = claimExtractor;
        this.enabled = enabled;
    }

    /**
     * Brings the stored claims in line with {@code description}. Empty when the feature is off or the provider
     * failed; then the previously stored claims (if any) stay untouched.
     */
    @Transactional
    public Optional<Refresh> refresh(Long roomId, String description) {
        if (!enabled || roomId == null) {
            return Optional.empty();
        }
        String hash = HonestyText.sha256(description);
        List<ListingClaim> stored = claimRepository.findByRoomIdOrderByIdAsc(roomId);
        if (!stored.isEmpty() && stored.stream().allMatch(claim -> hash.equals(claim.getDescriptionHash()))) {
            return Optional.of(new Refresh(stored, false, Map.of()));
        }
        if (description == null || description.isBlank()) {
            claimRepository.deleteByRoomId(roomId);
            return Optional.of(new Refresh(List.of(), false, Map.of()));
        }
        Optional<ClaimExtractor.Extraction> extraction = claimExtractor.extract(description);
        if (extraction.isEmpty()) {
            return Optional.empty();
        }
        claimRepository.deleteByRoomId(roomId);
        claimRepository.flush();
        List<ListingClaim> saved = extraction.get().claims().stream().map(valid -> {
            ListingClaim claim = new ListingClaim();
            claim.setRoomId(roomId);
            claim.setAspect(valid.aspect());
            claim.setClaimText(valid.claim());
            claim.setSourceQuote(valid.quote());
            claim.setDescriptionHash(hash);
            claim.setModel(extraction.get().model());
            return claimRepository.save(claim);
        }).toList();
        return Optional.of(new Refresh(saved, true, extraction.get().dropped()));
    }

    @Transactional(readOnly = true)
    public List<ListingClaim> claims(Long roomId) {
        return claimRepository.findByRoomIdOrderByIdAsc(roomId);
    }
}
