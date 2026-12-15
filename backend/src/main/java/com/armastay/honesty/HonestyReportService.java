package com.armastay.honesty;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.service.interfaces.IHonestyService;
import com.armastay.dto.Response;
import com.armastay.entity.HonestyFlagOverride;
import com.armastay.entity.HonestyOverrideAction;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.HonestyFlagOverrideRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.ReviewAspectMentionRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Life cycle of a listing's honesty report and who sees what.
 * <ul>
 *   <li>Recompute: refresh promises (only for a new description), tag new reviews, aggregate, store.</li>
 *   <li>A new guest-visible flag makes the report a DRAFT_FOR_HOST: the host is emailed and has
 *       honesty.host-grace-days to fix the description or reply before guests see it.</li>
 *   <li>Guests see only PUBLISHED reports: confirmed promises as pluses, contradicted ones as template text with
 *       exact review quotes. Hosts see their own full report; admins see everything and can dismiss a flag.</li>
 * </ul>
 * Without a provider the stored claims and tags are used; without any report nothing is shown, never an error.
 */
@Service
public class HonestyReportService implements IHonestyService {

    private static final Logger log = LoggerFactory.getLogger(HonestyReportService.class);
    static final int MAX_REPLY = 300;

    /** What report_json holds: the aggregate plus the description hash it was built from. */
    public record StoredReport(String descriptionHash, Integer honestyIndex, List<HonestyAggregator.ClaimResult> claims,
                               List<HonestyAggregator.Unpromised> unpromised, int notIndependent,
                               Set<HonestyAspect> heldFlags, Set<HonestyAspect> newcomerFlags) {

        /** Without the review trust layer. */
        public StoredReport(String descriptionHash, Integer honestyIndex, List<HonestyAggregator.ClaimResult> claims,
                            List<HonestyAggregator.Unpromised> unpromised) {
            this(descriptionHash, honestyIndex, claims, unpromised, 0, Set.of(), Set.of());
        }

        @com.fasterxml.jackson.annotation.JsonCreator
        public StoredReport {
            // Reports stored before 07b have neither notIndependent (Jackson gives 0) nor heldFlags.
            heldFlags = heldFlags == null ? Set.of() : Set.copyOf(heldFlags);
            newcomerFlags = newcomerFlags == null ? Set.of() : Set.copyOf(newcomerFlags); // TRU-6
        }

        Set<HonestyAspect> guestFlags() {
            return HonestyReportService.guestFlags(claims);
        }
    }

    private final RoomRepository roomRepository;
    private final ReviewRepository reviewRepository;
    private final ReviewAspectMentionRepository mentionRepository;
    private final HonestyFlagOverrideRepository overrideRepository;
    private final ListingHonestyReportRepository reportRepository;
    private final ListingClaimService claimService;
    private final ReviewTaggingService taggingService;
    private final HonestyAggregator aggregator;
    private final HonestyProperties properties;
    private final EmailService emailService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final boolean enabled;
    /** Ticked amenities as promises (AMN-6); optional so hand-built tests work without it. */
    private AmenityPromises amenityPromises;
    private com.armastay.amenities.AmenityCatalog amenityCatalog =
            com.armastay.amenities.AmenityCatalog.shared();

    /** Filterable copy of the claim statuses (CON-1); optional so hand-built tests work without it. */
    private com.armastay.repository.ListingHonestyAspectRepository aspectRepository;

    /** Weights and clusters of reviews (07b); optional so hand-built tests count every review fully. */
    private com.armastay.trust.ReviewTrustService reviewTrust;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setReviewTrust(com.armastay.trust.ReviewTrustService reviewTrust) {
        this.reviewTrust = reviewTrust;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setAspectRepository(com.armastay.repository.ListingHonestyAspectRepository aspectRepository) {
        this.aspectRepository = aspectRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setAmenityPromises(AmenityPromises amenityPromises) {
        this.amenityPromises = amenityPromises;
    }

    public HonestyReportService(RoomRepository roomRepository, ReviewRepository reviewRepository,
                                ReviewAspectMentionRepository mentionRepository, HonestyFlagOverrideRepository overrideRepository,
                                ListingHonestyReportRepository reportRepository, ListingClaimService claimService,
                                ReviewTaggingService taggingService, HonestyAggregator aggregator, HonestyProperties properties,
                                EmailService emailService, ObjectMapper objectMapper, PlatformTransactionManager transactionManager,
                                Clock clock, @Value("${honesty.enabled:true}") boolean enabled) {
        this.roomRepository = roomRepository;
        this.reviewRepository = reviewRepository;
        this.mentionRepository = mentionRepository;
        this.overrideRepository = overrideRepository;
        this.reportRepository = reportRepository;
        this.claimService = claimService;
        this.taggingService = taggingService;
        this.aggregator = aggregator;
        this.properties = properties;
        this.emailService = emailService;
        this.objectMapper = objectMapper;
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.enabled = enabled;
    }

    // ---------------------------------------------------------------- recompute

    /**
     * Full recompute for an approved listing (may call the model). delayMs spaces review tagging calls.
     * Empty when the feature is off or the listing is missing or not approved.
     */
    public Optional<StoredReport> recompute(Long roomId, long delayMs) {
        if (!enabled) {
            return Optional.empty();
        }
        Optional<Room> room = roomRepository.findById(roomId);
        if (room.isEmpty() || room.get().getModerationStatus() != RoomModerationStatus.APPROVED) {
            return Optional.empty();
        }
        String description = room.get().getRoomDescription();
        String hash = HonestyText.sha256(description);
        boolean knownWithoutPromises = storedReport(roomId)
                .map(previous -> hash.equals(previous.descriptionHash()) && claimService.claims(roomId).isEmpty())
                .orElse(false);
        if (!knownWithoutPromises) {
            claimService.refresh(roomId, description);
        }
        ReviewTaggingService.BatchResult tagging = taggingService.tagRoom(roomId, delayMs);
        log.info("Honesty recompute for room {}: tagged {}, cached {}, failed {}", roomId, tagging.tagged(), tagging.cached(), tagging.failed());
        return reaggregate(roomId, hash);
    }

    /** Aggregation and storage only, from stored claims, tags and overrides (no model call). */
    public Optional<StoredReport> reaggregate(Long roomId) {
        return roomRepository.findById(roomId).flatMap(room -> reaggregate(roomId, HonestyText.sha256(room.getRoomDescription())));
    }

    private Optional<StoredReport> reaggregate(Long roomId, String descriptionHash) {
        LocalDate today = LocalDate.now(clock);
        List<HonestyAggregator.Claim> claims = promises(roomId);
        Map<Long, LocalDate> reviewDates = reviewRepository.findByRoomId(roomId).stream()
                .collect(Collectors.toMap(Review::getId,
                        review -> review.getCreatedAt() == null ? today : review.getCreatedAt().toLocalDate(), (a, b) -> a));
        Map<Long, com.armastay.entity.ReviewTrust> trust = reviewTrust == null ? Map.of() : reviewTrust.refresh(roomId);
        List<HonestyAggregator.Mention> mentions = mentionRepository.findByRoomId(roomId).stream()
                .filter(mention -> reviewDates.containsKey(mention.getReviewId()))
                .map(mention -> {
                    com.armastay.entity.ReviewTrust row = trust.get(mention.getReviewId());
                    return new HonestyAggregator.Mention(mention.getReviewId(), mention.getAspect(), mention.getStance(),
                            mention.getQuote(), reviewDates.get(mention.getReviewId()),
                            row == null ? 1.0 : row.getWeight().doubleValue(), row == null ? null : row.getClusterId());
                })
                .toList();
        // Oldest first, ties by id: two decisions in the same second keep the order they were made in.
        List<HonestyAggregator.Override> overrides = overrideRepository.findByRoomIdOrderByCreatedAtDesc(roomId).stream()
                .sorted(java.util.Comparator.comparing(HonestyFlagOverride::getCreatedAt, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                        .thenComparing(HonestyFlagOverride::getId, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())))
                .map(item -> new HonestyAggregator.Override(item.getAspect(), item.getAction(), item.getText(), item.getCreatedAt()))
                .toList();
        // While an unusual wave is being checked, its bad reviews do not vote: what guests already see stays, and
        // a flag that exists only because of the wave waits for the admin (TRU-4).
        Set<Long> waiting = trust.values().stream()
                .filter(row -> row.getFlags().contains(com.armastay.trust.TrustFlag.BURST.name()))
                .map(com.armastay.entity.ReviewTrust::getReviewId).collect(Collectors.toSet());
        List<HonestyAggregator.Mention> counted = waiting.isEmpty() ? mentions
                : mentions.stream().filter(mention -> !waiting.contains(mention.reviewId())).toList();
        HonestyAggregator.Report report = aggregator.aggregate(claims, counted, overrides, today);
        Set<HonestyAspect> heldFlags = EnumSet.noneOf(HonestyAspect.class);
        if (!waiting.isEmpty()) {
            aggregator.aggregate(claims, mentions, overrides, today).claims().stream()
                    .filter(HonestyAggregator.ClaimResult::visibleToGuests).forEach(claim -> heldFlags.add(claim.aspect()));
            report.claims().stream().filter(HonestyAggregator.ClaimResult::visibleToGuests)
                    .forEach(claim -> heldFlags.remove(claim.aspect()));
        }
        // A flag that only the newcomer factors took away is neither shown nor lost: an admin looks at it (TRU-6).
        Set<HonestyAspect> newcomerFlags = EnumSet.noneOf(HonestyAspect.class);
        newcomerFlags.addAll(guestFlags(aggregator.aggregate(claims, ifNotNew(counted, trust), overrides, today).claims()));
        newcomerFlags.removeAll(guestFlags(report.claims()));
        newcomerFlags.removeAll(heldFlags);
        StoredReport stored = new StoredReport(descriptionHash, report.honestyIndex(), report.claims(), report.unpromised(),
                notIndependent(trust), heldFlags, newcomerFlags);
        save(roomId, stored, today);
        return Optional.of(stored);
    }

    private static List<HonestyAggregator.Mention> ifNotNew(List<HonestyAggregator.Mention> mentions,
                                                            Map<Long, com.armastay.entity.ReviewTrust> trust) {
        return mentions.stream().map(mention -> {
            com.armastay.entity.ReviewTrust row = trust.get(mention.reviewId());
            return row == null || row.getWeightIfNotNew() == null ? mention
                    : new HonestyAggregator.Mention(mention.reviewId(), mention.aspect(), mention.stance(), mention.quote(),
                            mention.reviewDate(), row.getWeightIfNotNew().doubleValue(), mention.clusterId());
        }).toList();
    }

    private static Set<HonestyAspect> guestFlags(List<HonestyAggregator.ClaimResult> claims) {
        Set<HonestyAspect> flags = EnumSet.noneOf(HonestyAspect.class);
        claims.stream().filter(HonestyAggregator.ClaimResult::visibleToGuests).forEach(claim -> flags.add(claim.aspect()));
        return flags;
    }

    /** Reviews that add no vote of their own: weight 0, or not the one that stands for its linked group. */
    static int notIndependent(Map<Long, com.armastay.entity.ReviewTrust> trust) {
        long votes = trust.values().stream().filter(row -> row.getWeight().signum() > 0)
                .map(com.armastay.entity.ReviewTrust::getClusterId).distinct().count();
        return (int) (trust.size() - votes);
    }

    /** Description promises first (exact quotes win), then ticked amenities (AMN-6). */
    List<HonestyAggregator.Claim> promises(Long roomId) {
        List<HonestyAggregator.Claim> claims = new ArrayList<>(claimService.claims(roomId).stream()
                .map(claim -> new HonestyAggregator.Claim(claim.getAspect(), claim.getClaimText(), claim.getSourceQuote()))
                .toList());
        if (amenityPromises != null) {
            claims.addAll(amenityPromises.claims(roomId));
        }
        return claims;
    }

    /** Stores the report and moves it through DRAFT_FOR_HOST / PUBLISHED. */
    private void save(Long roomId, StoredReport stored, LocalDate today) {
        transactions.executeWithoutResult(status -> {
            Optional<ListingHonestyReport> existing = reportRepository.findById(roomId);
            Set<HonestyAspect> before = existing.flatMap(this::read).map(StoredReport::guestFlags).orElse(Set.of());
            Set<HonestyAspect> now = stored.guestFlags();
            Set<HonestyAspect> added = EnumSet.noneOf(HonestyAspect.class);
            added.addAll(now);
            added.removeAll(before);
            ListingHonestyReport report = existing.orElseGet(ListingHonestyReport::new);
            report.setRoomId(roomId);
            report.setHonestyIndex(stored.honestyIndex());
            report.setReportJson(write(stored));
            report.setNewcomerCheck(!stored.newcomerFlags().isEmpty());
            report.setGeneratedAt(LocalDateTime.now(clock));
            boolean notify = false;
            if (now.isEmpty()) {
                // Nothing to warn about: confirmed promises can be shown right away.
                report.setStatus(HonestyReportStatus.PUBLISHED);
                report.setPublishAfter(null);
            } else if (existing.isEmpty() || !added.isEmpty()) {
                int grace = Math.max(0, properties.getHostGraceDays());
                report.setPublishAfter(today.plusDays(grace));
                report.setStatus(grace == 0 ? HonestyReportStatus.PUBLISHED : HonestyReportStatus.DRAFT_FOR_HOST);
                report.setHostNotifiedAt(LocalDateTime.now(clock));
                notify = true;
            }
            reportRepository.save(report);
            saveAspects(roomId, stored);
            if (notify) {
                notifyHost(roomId, now, report.getPublishAfter());
            }
        });
    }

    /** The same statuses as rows search can filter on, in the same transaction as the report. */
    private void saveAspects(Long roomId, StoredReport stored) {
        if (aspectRepository == null) {
            return;
        }
        aspectRepository.deleteByRoomId(roomId);
        aspectRepository.saveAll(stored.claims().stream()
                .map(claim -> new com.armastay.entity.ListingHonestyAspect(roomId, claim.aspect(), claim.status(),
                        claim.supporting(), claim.contradicting(), claim.visibleToGuests()))
                .toList());
    }

    private void notifyHost(Long roomId, Set<HonestyAspect> flags, LocalDate publishAfter) {
        roomRepository.findById(roomId).ifPresent(room -> {
            User owner = room.getOwner();
            if (owner == null || owner.getEmail() == null) {
                return;
            }
            try {
                emailService.sendHonestyDraftNotice(owner, room,
                        flags.stream().map(aspect -> aspect.label("ru")).toList(), publishAfter);
            } catch (RuntimeException exception) {
                log.warn("Honesty notice for room {} not sent: {}", roomId, exception.getMessage());
            }
        });
    }

    /** Daily: drafts whose grace period is over become visible to guests. Returns how many were published. */
    public int publishDue() {
        LocalDate today = LocalDate.now(clock);
        List<ListingHonestyReport> due = reportRepository.findByStatusAndPublishAfterLessThanEqual(HonestyReportStatus.DRAFT_FOR_HOST, today);
        due.forEach(report -> report.setStatus(HonestyReportStatus.PUBLISHED));
        reportRepository.saveAll(due);
        return due.size();
    }

    // ---------------------------------------------------------------- views

    /** Guests: only a PUBLISHED report, only confirmed pluses and visible contradictions. Empty = show nothing. */
    @Override
    public Optional<Map<String, Object>> guestView(Long roomId, String lang) {
        // A listing hidden from guests (pending re-moderation, rejected) shows nothing, like its room page.
        if (roomRepository.findById(roomId).map(room -> room.getModerationStatus() != RoomModerationStatus.APPROVED).orElse(true)) {
            return Optional.empty();
        }
        Optional<ListingHonestyReport> entity = reportRepository.findById(roomId)
                .filter(report -> report.getStatus() == HonestyReportStatus.PUBLISHED);
        Optional<StoredReport> stored = entity.flatMap(this::read);
        if (stored.isEmpty()) {
            return Optional.empty();
        }
        List<String> confirmed = stored.get().claims().stream()
                .filter(claim -> claim.status() == ClaimStatus.CONFIRMED)
                .map(claim -> claim.aspect().label(lang))
                .toList();
        List<Map<String, Object>> contradicted = stored.get().claims().stream()
                .filter(HonestyAggregator.ClaimResult::visibleToGuests)
                .map(claim -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("aspect", claim.aspect().name());
                    row.put("aspectLabel", claim.aspect().label(lang));
                    row.put("text", warning(claim, lang));
                    row.put("quotes", claim.contradictingQuotes().stream().map(HonestyAggregator.Quote::text).toList());
                    row.put("hostReply", claim.hostReply());
                    return row;
                })
                .toList();
        if (confirmed.isEmpty() && contradicted.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("honestyIndex", stored.get().honestyIndex());
        view.put("confirmed", confirmed);
        view.put("contradicted", contradicted);
        // A number only: never which reviews or why (TRU-5).
        view.put("notIndependent", stored.get().notIndependent());
        view.put("generatedAt", entity.get().getGeneratedAt().toString());
        return Optional.of(view);
    }

    @Override
    public Optional<Map<String, Object>> publishedEvidence(Long roomId) {
        // The same visibility rule as the room page.
        if (guestView(roomId, "en").isEmpty()) {
            return Optional.empty();
        }
        return storedReport(roomId).map(stored -> {
            List<Map<String, Object>> confirmed = new ArrayList<>();
            List<Map<String, Object>> contradicted = new ArrayList<>();
            for (HonestyAggregator.ClaimResult claim : stored.claims()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("aspect", claim.aspect().name());
                row.put("supporting", claim.supporting());
                row.put("contradicting", claim.contradicting());
                row.put("total", claim.supporting() + claim.contradicting());
                if (claim.status() == ClaimStatus.CONFIRMED) {
                    confirmed.add(row);
                } else if (claim.visibleToGuests()) {
                    claim.contradictingQuotes().stream().findFirst().ifPresent(quote -> row.put("quote", quote.text()));
                    contradicted.add(row);
                }
            }
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("honestyIndex", stored.honestyIndex());
            view.put("confirmed", confirmed);
            view.put("contradicted", contradicted);
            return view;
        });
    }

    /** "В описании: «…». 3 из 4 гостей пишут иначе." A template with exact quotes, never model text. */
    static String warning(HonestyAggregator.ClaimResult claim, String lang) {
        int judged = claim.supporting() + claim.contradicting();
        String quote = claim.sourceQuote();
        String key = lang == null ? "en" : lang.trim().toLowerCase(Locale.ROOT);
        if (claim.fromAmenity()) {
            // "Хозяин отметил удобство «Кондиционер». 3 из 4 гостей пишут иначе." Same thresholds, different source.
            String names = AmenityPromises.labels(com.armastay.amenities.AmenityCatalog.shared(), claim.amenities(), quote, key);
            return switch (key) {
                case "ru" -> "Хозяин отметил удобство «" + names + "». " + claim.contradicting() + " из " + judged + " гостей пишут иначе.";
                case "hy" -> "Տանտերը նշել է «" + names + "» հարմարությունը։ " + judged + " հյուրից " + claim.contradicting() + "-ը այլ բան են գրում։";
                default -> "The host ticked the amenity “" + names + "”. " + claim.contradicting() + " of " + judged + " guests say otherwise.";
            };
        }
        return switch (key) {
            case "ru" -> "В описании: «" + quote + "». " + claim.contradicting() + " из " + judged + " гостей пишут иначе.";
            case "hy" -> "Նկարագրությունում՝ «" + quote + "»։ " + judged + " հյուրից " + claim.contradicting() + "-ը այլ բան են գրում։";
            default -> "The description says: “" + quote + "”. " + claim.contradicting() + " of " + judged + " guests say otherwise.";
        };
    }

    /** The host's own full report, drafts and disputes included. */
    @Override
    public Response hostView(User landlord, Long roomId, String lang) {
        Optional<Response> denied = requireOwner(landlord, roomId);
        if (denied.isPresent()) {
            return denied.get();
        }
        Response response = ok();
        response.setData(fullView(roomId, lang).orElse(null));
        return response;
    }

    /** A public reply of the host to one flag (≤ 300 characters, plain text); shown to guests with the flag. */
    @Override
    public Response hostReply(User landlord, Long roomId, String aspectValue, String text) {
        Optional<Response> denied = requireOwner(landlord, roomId);
        if (denied.isPresent()) {
            return denied.get();
        }
        Optional<HonestyAspect> aspect = HonestyAspect.parse(aspectValue);
        if (aspect.isEmpty() || promises(roomId).stream().noneMatch(claim -> claim.aspect() == aspect.get())) {
            return error(400, "This listing makes no promise about that aspect");
        }
        Optional<String> clean = cleanReply(text);
        if (clean.isEmpty()) {
            return error(400, "Reply must be 1-" + MAX_REPLY + " characters of plain text without links");
        }
        saveOverride(roomId, aspect.get(), HonestyOverrideAction.HOST_REPLY, clean.get(), landlord.getId());
        reaggregate(roomId);
        return hostView(landlord, roomId, "en");
    }

    /** Admin: hide a flag as a false alarm, with a reason. It comes back with a newer contradicting review. */
    @Override
    public Response dismiss(Long adminUserId, Long roomId, String aspectValue, String reason) {
        Optional<HonestyAspect> aspect = HonestyAspect.parse(aspectValue);
        if (aspect.isEmpty()) {
            return error(400, "Unknown aspect");
        }
        if (reason == null || reason.isBlank()) {
            return error(400, "A reason is required");
        }
        if (roomRepository.findById(roomId).isEmpty()) {
            return error(404, "Room Not Found");
        }
        saveOverride(roomId, aspect.get(), HonestyOverrideAction.DISMISSED, reason.trim().length() > 500 ? reason.trim().substring(0, 500) : reason.trim(), adminUserId);
        reaggregate(roomId);
        Response response = ok();
        response.setData(fullView(roomId, "en").orElse(null));
        return response;
    }

    /**
     * Admin moderation of a host reply: a newer HOST_REPLY override without text hides it from guests and the host
     * page; the old text stays in honesty_flag_overrides as history.
     */
    @Override
    public Response removeReply(Long adminUserId, Long roomId, String aspectValue) {
        Optional<HonestyAspect> aspect = HonestyAspect.parse(aspectValue);
        if (aspect.isEmpty()) {
            return error(400, "Unknown aspect");
        }
        if (roomRepository.findById(roomId).isEmpty()) {
            return error(404, "Room Not Found");
        }
        saveOverride(roomId, aspect.get(), HonestyOverrideAction.HOST_REPLY, null, adminUserId);
        reaggregate(roomId);
        Response response = ok();
        response.setData(fullView(roomId, "en").orElse(null));
        return response;
    }

    /** Admin list: reports, optionally of one status, flagged ones first. */
    @Override
    public Response adminList(String status, String lang) {
        List<ListingHonestyReport> reports;
        if (status == null || status.isBlank()) {
            reports = reportRepository.findAll();
        } else {
            try {
                reports = reportRepository.findByStatusOrderByGeneratedAtDesc(HonestyReportStatus.valueOf(status.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                return error(400, "Invalid status: " + status);
            }
        }
        Map<Long, Room> rooms = roomRepository.findAllById(reports.stream().map(ListingHonestyReport::getRoomId).toList()).stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ListingHonestyReport report : reports) {
            read(report).ifPresent(stored -> {
                Map<String, Object> row = fullRow(report, stored, lang);
                Room room = rooms.get(report.getRoomId());
                row.put("hotelName", room == null ? null : room.getHotelName());
                row.put("city", room == null ? null : room.getCity());
                rows.add(row);
            });
        }
        rows.sort((a, b) -> Boolean.compare((Boolean) b.get("hasFlags"), (Boolean) a.get("hasFlags")));
        Response response = ok();
        response.setData(rows);
        return response;
    }

    private Optional<Map<String, Object>> fullView(Long roomId, String lang) {
        return reportRepository.findById(roomId).flatMap(report -> read(report).map(stored -> fullRow(report, stored, lang)));
    }

    private Map<String, Object> fullRow(ListingHonestyReport report, StoredReport stored, String lang) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("roomId", report.getRoomId());
        row.put("status", report.getStatus().name());
        row.put("honestyIndex", stored.honestyIndex());
        row.put("publishAfter", report.getPublishAfter() == null ? null : report.getPublishAfter().toString());
        row.put("daysUntilPublic", report.getStatus() == HonestyReportStatus.DRAFT_FOR_HOST && report.getPublishAfter() != null
                ? Math.max(0, ChronoUnit.DAYS.between(LocalDate.now(clock), report.getPublishAfter())) : null);
        row.put("hasFlags", stored.claims().stream().anyMatch(claim -> claim.status() == ClaimStatus.CONTRADICTED));
        row.put("claims", claimRows(stored.claims(), lang));
        row.put("guestsOftenMention", unpromisedRows(stored.unpromised(), lang));
        row.put("generatedAt", report.getGeneratedAt().toString());
        return row;
    }

    /** One row per promise for host, admin and preview views. */
    static List<Map<String, Object>> claimRows(List<HonestyAggregator.ClaimResult> claims, String lang) {
        return claims.stream().map(claim -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("aspect", claim.aspect().name());
            item.put("aspectLabel", claim.aspect().label(lang));
            item.put("claim", claim.claimText());
            item.put("sourceQuote", claim.fromAmenity()
                    ? AmenityPromises.labels(com.armastay.amenities.AmenityCatalog.shared(), claim.amenities(), claim.sourceQuote(), lang)
                    : claim.sourceQuote());
            item.put("source", claim.source());
            item.put("status", claim.status().name());
            item.put("supporting", claim.supporting());
            item.put("contradicting", claim.contradicting());
            item.put("quotes", claim.contradictingQuotes().stream().map(HonestyAggregator.Quote::text).toList());
            item.put("dismissed", claim.dismissed());
            item.put("visibleToGuests", claim.visibleToGuests());
            item.put("hostReply", claim.hostReply());
            if (claim.visibleToGuests()) {
                item.put("guestText", warning(claim, lang));
            }
            return item;
        }).toList();
    }

    /** "Guests often mention" rows (aspects not promised). */
    static List<Map<String, Object>> unpromisedRows(List<HonestyAggregator.Unpromised> unpromised, String lang) {
        return unpromised.stream().map(item -> {
            Map<String, Object> mention = new LinkedHashMap<>();
            mention.put("aspect", item.aspect().name());
            mention.put("aspectLabel", item.aspect().label(lang));
            mention.put("complaints", item.contradicting());
            mention.put("example", item.example().text());
            return mention;
        }).toList();
    }

    // ---------------------------------------------------------------- helpers

    /** Plain text, 1..300 characters, no links or e-mail addresses (a public text next to guest quotes). */
    static Optional<String> cleanReply(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String clean = text.replaceAll("[\\p{Cntrl}&&[^\n]]", "").replaceAll("\\s+", " ").trim();
        if (clean.isEmpty() || clean.length() > MAX_REPLY
                || clean.matches("(?is).*(https?://|www\\.|<[a-z/]|[\\w.+-]+@[\\w-]+\\.[a-z]{2,}).*")) {
            return Optional.empty();
        }
        return Optional.of(clean);
    }

    private void saveOverride(Long roomId, HonestyAspect aspect, HonestyOverrideAction action, String text, Long userId) {
        HonestyFlagOverride override = new HonestyFlagOverride();
        override.setRoomId(roomId);
        override.setAspect(aspect);
        override.setAction(action);
        override.setText(text);
        override.setUserId(userId);
        override.setCreatedAt(LocalDateTime.now(clock));
        overrideRepository.save(override);
    }

    private Optional<Response> requireOwner(User landlord, Long roomId) {
        Optional<Room> room = roomRepository.findById(roomId);
        if (room.isEmpty()) {
            return Optional.of(error(404, "Room Not Found"));
        }
        if (landlord == null || room.get().getOwner() == null || !room.get().getOwner().getId().equals(landlord.getId())) {
            return Optional.of(error(403, "This listing is not yours"));
        }
        return Optional.empty();
    }

    /** Flags that exist only because of an unusual wave of reviews and wait for the admin's check (TRU-4). */
    public Set<HonestyAspect> heldFlags(Long roomId) {
        return storedReport(roomId).map(StoredReport::heldFlags).orElse(Set.of());
    }

    /** Listings with a flag that only the newcomer factors took away: room id → those aspects, oldest report first. */
    public Map<Long, Set<HonestyAspect>> newcomerFlags() {
        Map<Long, Set<HonestyAspect>> flags = new LinkedHashMap<>();
        reportRepository.findByNewcomerCheckTrueOrderByGeneratedAtAsc()
                .forEach(report -> read(report).ifPresent(stored -> flags.put(report.getRoomId(), stored.newcomerFlags())));
        return flags;
    }

    /** Aspects with a flag (a host's draft included) or a held one. */
    public Set<HonestyAspect> flaggedAspects(Long roomId) {
        Set<HonestyAspect> flagged = EnumSet.noneOf(HonestyAspect.class);
        storedReport(roomId).ifPresent(stored -> {
            stored.claims().stream().filter(claim -> claim.status() == ClaimStatus.CONTRADICTED)
                    .forEach(claim -> flagged.add(claim.aspect()));
            flagged.addAll(stored.heldFlags());
        });
        return flagged;
    }

    Optional<StoredReport> storedReport(Long roomId) {
        return reportRepository.findById(roomId).flatMap(this::read);
    }

    private Optional<StoredReport> read(ListingHonestyReport report) {
        try {
            return Optional.of(objectMapper.readValue(report.getReportJson(), StoredReport.class));
        } catch (Exception exception) {
            log.warn("Unreadable honesty report for room {}", report.getRoomId());
            return Optional.empty();
        }
    }

    private String write(StoredReport stored) {
        try {
            return objectMapper.writeValueAsString(stored);
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot store honesty report", exception);
        }
    }

    private static Response ok() {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        return response;
    }

    private static Response error(int status, String message) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        return response;
    }
}
