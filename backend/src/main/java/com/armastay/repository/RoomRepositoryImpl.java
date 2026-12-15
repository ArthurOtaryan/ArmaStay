package com.armastay.repository;

import com.armastay.ai.support.GeoDistance;
import com.armastay.amenities.AmenityCatalog;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.RoomPriceOperator;
import com.armastay.dto.RoomSearchSortBy;
import com.armastay.dto.RatingOperator;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingHonestyAspect;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.RoomAmenity;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.StayBlock;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import com.armastay.service.search.HonestRank;
import com.armastay.service.search.TownRatings;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Repository
public class RoomRepositoryImpl implements RoomRepositoryCustom {

    private static final int PROXIMITY_CANDIDATE_CAP = 500;

    @PersistenceContext
    private EntityManager entityManager;

    /** Weight of the honesty index in the "Checked by guests" order; see application.properties. */
    @Value("${search.honest-rank.weight:1.0}")
    private double honestRankWeight = 1.0;

    @Override
    public List<Room> searchRooms(RoomSearchCriteria criteria) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Room> query = cb.createQuery(Room.class);
        Root<Room> room = query.from(Room.class);

        List<Predicate> predicates = buildPredicates(cb, query, room, criteria);
        query.where(predicates.toArray(new Predicate[0]));

        boolean proximity = criteria.getNearLatitude() != null && criteria.getNearLongitude() != null;
        int page = pageOf(criteria);
        int offset = page * criteria.getLimit();
        if (!proximity) {
            applyOrdering(cb, query, room, criteria);
            return entityManager.createQuery(query)
                    .setFirstResult(offset)
                    .setMaxResults(criteria.getLimit())
                    .getResultList();
        }

        // Nearest first in SQL (flat-earth distance is enough to rank inside a 200 km box),
        // so the cap drops the farthest candidates instead of arbitrary ones.
        query.orderBy(cb.asc(approximateDistanceSquared(cb, room, criteria)), cb.asc(room.get("id")));
        List<Room> candidates = entityManager.createQuery(query)
                .setMaxResults(PROXIMITY_CANDIDATE_CAP)
                .getResultList();

        double centerLat = criteria.getNearLatitude();
        double centerLon = criteria.getNearLongitude();
        double radiusKm = criteria.getRadiusKm() != null ? criteria.getRadiusKm() : 50.0;

        Comparator<RoomDistance> byDistance = Comparator.comparingDouble(RoomDistance::distanceKm);
        if (criteria.getSortBy() == RoomSearchSortBy.DISTANCE
                && criteria.getSortDirection() == Sort.Direction.DESC) {
            byDistance = byDistance.reversed();
        }
        if (criteria.getSortBy() == RoomSearchSortBy.GUEST_CHECKED) {
            Map<Long, Double> scores = honestScores(candidates);
            byDistance = Comparator.comparingDouble((RoomDistance item) -> scores.get(item.room().getId())).reversed()
                    .thenComparingDouble(RoomDistance::distanceKm);
        }

        return candidates.stream()
                .filter(candidate -> candidate.getLatitude() != null && candidate.getLongitude() != null)
                .map(candidate -> new RoomDistance(
                        candidate,
                        GeoDistance.km(centerLat, centerLon, candidate.getLatitude(), candidate.getLongitude())
                ))
                .filter(item -> item.distanceKm() <= radiusKm)
                .sorted(byDistance.thenComparing(item -> item.room().getId()))
                .skip(offset)
                .limit(criteria.getLimit())
                .map(RoomDistance::room)
                .toList();
    }

    @Override
    public long countRooms(RoomSearchCriteria criteria) {
        boolean proximity = criteria.getNearLatitude() != null && criteria.getNearLongitude() != null;
        if (proximity) {
            RoomSearchCriteria unpaged = copyWithoutPage(criteria);
            return searchRooms(unpaged).size();
        }

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Room> room = countQuery.from(Room.class);
        countQuery.select(cb.count(room));
        countQuery.where(buildPredicates(cb, countQuery, room, criteria).toArray(new Predicate[0]));
        Long count = entityManager.createQuery(countQuery).getSingleResult();
        return count == null ? 0L : count;
    }

    private Expression<Double> approximateDistanceSquared(CriteriaBuilder cb, Root<Room> room, RoomSearchCriteria criteria) {
        double lonScale = Math.max(0.2, Math.cos(Math.toRadians(criteria.getNearLatitude())));
        Expression<Double> dLat = cb.diff(room.<Double>get("latitude"), criteria.getNearLatitude());
        Expression<Double> dLon = cb.prod(cb.diff(room.<Double>get("longitude"), criteria.getNearLongitude()), lonScale);
        return cb.sum(cb.prod(dLat, dLat), cb.prod(dLon, dLon));
    }

    private RoomSearchCriteria copyWithoutPage(RoomSearchCriteria criteria) {
        RoomSearchCriteria copy = new RoomSearchCriteria();
        copy.setRoomIds(criteria.getRoomIds());
        copy.setCity(criteria.getCity());
        copy.setCityIn(criteria.getCityIn());
        copy.setNearCity(criteria.getNearCity());
        copy.setMarz(criteria.getMarz());
        copy.setStayTag(criteria.getStayTag());
        copy.setRoomType(criteria.getRoomType());
        copy.setRoomTypeExact(criteria.isRoomTypeExact());
        copy.setPropertyKind(criteria.getPropertyKind());
        copy.setApartmentRooms(criteria.getApartmentRooms());
        copy.setMinRoomPrice(criteria.getMinRoomPrice());
        copy.setMaxRoomPrice(criteria.getMaxRoomPrice());
        copy.setMinRoomPriceOperator(criteria.getMinRoomPriceOperator());
        copy.setMaxRoomPriceOperator(criteria.getMaxRoomPriceOperator());
        copy.setMinAvgRating(criteria.getMinAvgRating());
        copy.setRatingOperator(criteria.getRatingOperator());
        copy.setMinRoomPriceOperator(criteria.getMinRoomPriceOperator());
        copy.setMaxRoomPriceOperator(criteria.getMaxRoomPriceOperator());
        copy.setMinMaxAdults(criteria.getMinMaxAdults());
        copy.setMinMaxChildren(criteria.getMinMaxChildren());
        copy.setEventProtection(criteria.getEventProtection());
        copy.setAmenities(criteria.getAmenities());
        copy.setConfirmedAspects(criteria.getConfirmedAspects());
        copy.setExcludeContradicted(criteria.isExcludeContradicted());
        copy.setCheckInDate(criteria.getCheckInDate());
        copy.setCheckOutDate(criteria.getCheckOutDate());
        copy.setNearLatitude(criteria.getNearLatitude());
        copy.setNearLongitude(criteria.getNearLongitude());
        copy.setRadiusKm(criteria.getRadiusKm());
        copy.setSortBy(criteria.getSortBy());
        copy.setSortDirection(criteria.getSortDirection());
        copy.setLimit(PROXIMITY_CANDIDATE_CAP);
        copy.setPage(0);
        return copy;
    }

    private int pageOf(RoomSearchCriteria criteria) {
        if (criteria.getPage() == null || criteria.getPage() < 0) {
            return 0;
        }
        return criteria.getPage();
    }

    private List<Predicate> buildPredicates(
            CriteriaBuilder cb,
            CriteriaQuery<?> query,
            Root<Room> room,
            RoomSearchCriteria criteria
    ) {
        List<Predicate> predicates = new ArrayList<>();

        if (criteria.getRoomIds() != null) {
            predicates.add(criteria.getRoomIds().isEmpty() ? cb.disjunction() : room.get("id").in(criteria.getRoomIds()));
        }

        if (criteria.getCity() != null) {
            predicates.add(cb.equal(room.get("city"), criteria.getCity()));
        } else if (criteria.getCityIn() != null && !criteria.getCityIn().isEmpty()) {
            predicates.add(room.get("city").in(criteria.getCityIn()));
        } else if (criteria.getMarz() != null || criteria.getStayTag() != null) {
            predicates.add(cb.disjunction());
        }

        if (criteria.getRoomType() != null) {
            if (criteria.isRoomTypeExact()) {
                predicates.add(cb.equal(room.get("roomType"), criteria.getRoomType()));
            } else {
                // Partial name ("lux"): escape LIKE wildcards typed by the user.
                String escaped = criteria.getRoomType()
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
                predicates.add(cb.like(room.get("roomType"), "%" + escaped + "%", '\\'));
            }
        }

        if (criteria.getPropertyKind() != null) {
            predicates.add(cb.equal(room.get("propertyKind"), criteria.getPropertyKind()));
        }

        if (criteria.getApartmentRooms() != null) {
            predicates.add(cb.equal(room.get("apartmentRooms"), criteria.getApartmentRooms()));
        }

        if (criteria.getMinRoomPrice() != null) {
            predicates.add(pricePredicate(cb, room, criteria.getMinRoomPrice(), criteria.getMinRoomPriceOperator(), true));
        }

        if (criteria.getMaxRoomPrice() != null) {
            predicates.add(pricePredicate(cb, room, criteria.getMaxRoomPrice(), criteria.getMaxRoomPriceOperator(), false));
        }

        if (criteria.getMinMaxAdults() != null) {
            predicates.add(cb.greaterThanOrEqualTo(room.get("maxAdults"), criteria.getMinMaxAdults()));
        }

        if (criteria.getMinMaxChildren() != null) {
            predicates.add(cb.greaterThanOrEqualTo(room.get("maxChildren"), criteria.getMinMaxChildren()));
        }

        if (Boolean.TRUE.equals(criteria.getEventProtection())) {
            predicates.add(cb.isTrue(room.get("eventProtection")));
        }

        if (criteria.getAmenities() != null && !criteria.getAmenities().isEmpty()) {
            // AND over amenities in one subquery: room_id IN (SELECT room_id FROM room_amenities
            // WHERE code IN (:codes) GROUP BY room_id HAVING COUNT(DISTINCT code) = :n). Index (code, room_id).
            java.util.List<String> codes = criteria.getAmenities().stream().distinct().toList();
            Subquery<Long> withAll = query.subquery(Long.class);
            Root<RoomAmenity> amenity = withAll.from(RoomAmenity.class);
            withAll.select(amenity.get("roomId"))
                    .where(amenity.get("code").in(codes))
                    .groupBy(amenity.get("roomId"))
                    .having(cb.equal(cb.countDistinct(amenity.get("code")), (long) codes.size()));
            predicates.add(room.get("id").in(withAll));
        }

        addHonestyPredicates(predicates, cb, query, room, criteria);

        if (criteria.getMinAvgRating() != null) {
            // Stored per listing (V26); a rating filter skips listings with no reviews.
            predicates.add(cb.greaterThan(room.get("reviewCount"), 0));
            predicates.add(ratingPredicate(cb, room.get("avgRating"), criteria.getMinAvgRating(),
                    criteria.getRatingOperator()));
        }

        if (criteria.getCheckInDate() != null && criteria.getCheckOutDate() != null) {
            Subquery<Long> bookedRoomIds = query.subquery(Long.class);
            Root<Booking> bookingRoot = bookedRoomIds.from(Booking.class);
            bookedRoomIds.select(bookingRoot.get("room").get("id"))
                    .where(cb.and(
                            occupyingBooking(cb, bookingRoot),
                            cb.lessThan(bookingRoot.get("checkInDate"), criteria.getCheckOutDate()),
                            cb.greaterThan(bookingRoot.get("checkOutDate"), criteria.getCheckInDate())
                    ));
            predicates.add(cb.not(room.get("id").in(bookedRoomIds)));

            Subquery<Long> blockedRoomIds = query.subquery(Long.class);
            Root<StayBlock> blockRoot = blockedRoomIds.from(StayBlock.class);
            blockedRoomIds.select(blockRoot.get("room").get("id"))
                    .where(cb.and(
                            cb.lessThan(blockRoot.get("startDate"), criteria.getCheckOutDate()),
                            cb.greaterThan(blockRoot.get("endDate"), criteria.getCheckInDate())
                    ));
            predicates.add(cb.not(room.get("id").in(blockedRoomIds)));
        }

        if (criteria.getNearLatitude() != null && criteria.getNearLongitude() != null) {
            double radiusKm = criteria.getRadiusKm() != null ? criteria.getRadiusKm() : 50.0;
            double latDelta = radiusKm / 111.0;
            double lonScale = Math.max(0.2, Math.cos(Math.toRadians(criteria.getNearLatitude())));
            double lonDelta = radiusKm / (111.320 * lonScale);
            predicates.add(cb.isNotNull(room.get("latitude")));
            predicates.add(cb.isNotNull(room.get("longitude")));
            predicates.add(cb.between(
                    room.get("latitude"),
                    criteria.getNearLatitude() - latDelta,
                    criteria.getNearLatitude() + latDelta
            ));
            predicates.add(cb.between(
                    room.get("longitude"),
                    criteria.getNearLongitude() - lonDelta,
                    criteria.getNearLongitude() + lonDelta
            ));
        }

        predicates.add(cb.equal(room.get("moderationStatus"), RoomModerationStatus.APPROVED));

        return predicates;
    }

    /** Filters on published honesty reports (CON-1): one subquery each, index (aspect, status, room_id). */
    private void addHonestyPredicates(List<Predicate> predicates, CriteriaBuilder cb, CriteriaQuery<?> query,
                                      Root<Room> room, RoomSearchCriteria criteria) {
        List<HonestyAspect> confirmed = criteria.getConfirmedAspects() == null
                ? List.of() : criteria.getConfirmedAspects().stream().distinct().toList();
        if (!confirmed.isEmpty()) {
            Subquery<Long> withAll = query.subquery(Long.class);
            Root<ListingHonestyAspect> row = withAll.from(ListingHonestyAspect.class);
            withAll.select(row.get("roomId"))
                    .where(publishedRow(cb, withAll, row),
                            row.get("aspect").in(confirmed),
                            cb.equal(row.get("status"), ClaimStatus.CONFIRMED))
                    .groupBy(row.get("roomId"))
                    .having(cb.equal(cb.countDistinct(row.get("aspect")), (long) confirmed.size()));
            predicates.add(room.get("id").in(withAll));
        }
        if (criteria.isExcludeContradicted()) {
            Set<HonestyAspect> requested = new LinkedHashSet<>(confirmed);
            if (criteria.getAmenities() != null) {
                criteria.getAmenities().forEach(code -> AmenityCatalog.shared().find(code)
                        .map(AmenityCatalog.Amenity::aspect).ifPresent(requested::add));
            }
            if (!requested.isEmpty()) {
                Subquery<Long> flagged = query.subquery(Long.class);
                Root<ListingHonestyAspect> row = flagged.from(ListingHonestyAspect.class);
                flagged.select(row.get("roomId"))
                        .where(publishedRow(cb, flagged, row),
                                row.get("aspect").in(requested),
                                cb.isTrue(row.get("guestFlag")));
                predicates.add(cb.not(room.get("id").in(flagged)));
            }
        }
    }

    /** A draft the host still has time to answer must not influence what guests see. */
    private Predicate publishedRow(CriteriaBuilder cb, Subquery<Long> query, Root<ListingHonestyAspect> row) {
        Root<ListingHonestyReport> report = query.from(ListingHonestyReport.class);
        return cb.and(
                cb.equal(report.get("roomId"), row.get("roomId")),
                cb.equal(report.get("status"), HonestyReportStatus.PUBLISHED));
    }

    private Predicate ratingPredicate(
            CriteriaBuilder cb,
            Expression<Double> rating,
            Double expected,
            RatingOperator operator
    ) {
        RatingOperator effective = operator == null ? RatingOperator.GTE : operator;
        var actual = cb.coalesce(rating, 0.0);
        return switch (effective) {
            case GT -> cb.greaterThan(actual, expected);
            case GTE -> cb.greaterThanOrEqualTo(actual, expected);
            case LT -> cb.lessThan(actual, expected);
            case LTE -> cb.lessThanOrEqualTo(actual, expected);
            case EQ -> cb.equal(actual, expected);
        };
    }

    private Predicate pricePredicate(CriteriaBuilder cb, Root<Room> room, java.math.BigDecimal price,
                                     RoomPriceOperator operator, boolean minimum) {
        RoomPriceOperator effective = operator == null ? (minimum ? RoomPriceOperator.GTE : RoomPriceOperator.LTE) : operator;
        return switch (effective) {
            case GT -> cb.greaterThan(room.get("roomPrice"), price);
            case GTE -> cb.greaterThanOrEqualTo(room.get("roomPrice"), price);
            case LT -> cb.lessThan(room.get("roomPrice"), price);
            case LTE -> cb.lessThanOrEqualTo(room.get("roomPrice"), price);
        };
    }

    private void applyOrdering(
            CriteriaBuilder cb,
            CriteriaQuery<Room> query,
            Root<Room> room,
            RoomSearchCriteria criteria
    ) {
        Sort.Direction direction = criteria.getSortDirection() != null
                ? criteria.getSortDirection()
                : Sort.Direction.DESC;
        RoomSearchSortBy sortBy = criteria.getSortBy() != null
                ? criteria.getSortBy()
                : RoomSearchSortBy.ID;

        if (sortBy == RoomSearchSortBy.ROOM_PRICE) {
            query.orderBy(direction.isAscending()
                    ? cb.asc(room.get("roomPrice"))
                    : cb.desc(room.get("roomPrice")));
            return;
        }

        if (sortBy == RoomSearchSortBy.GUEST_CHECKED) {
            // Always best first: the opposite order has no use for a guest.
            query.orderBy(cb.desc(honestScore(cb, query, room)), cb.asc(room.get("id")));
            return;
        }

        if (sortBy == RoomSearchSortBy.AVG_RATING) {
            // Bayesian, so neither one 5★ review nor a listing without reviews ends up first or last by itself.
            Expression<Double> rating = bayesianRating(cb, room);
            query.orderBy(
                    direction.isAscending() ? cb.asc(rating) : cb.desc(rating),
                    cb.desc(room.get("reviewCount")),
                    cb.asc(room.get("id")));
            return;
        }

        query.orderBy(direction.isAscending()
                ? cb.asc(room.get("id"))
                : cb.desc(room.get("id")));
    }

    /** {@link HonestRank#rating} in SQL: the town averages are read once. */
    private Expression<Double> bayesianRating(CriteriaBuilder cb, Root<Room> room) {
        TownRatings averages = townRatings();
        Expression<Double> townAverage = cb.literal(averages.country());
        if (!averages.byTown().isEmpty()) {
            CriteriaBuilder.SimpleCase<String, Double> byTown = cb.<String, Double>selectCase(room.<String>get("city"));
            for (Map.Entry<String, Double> town : averages.byTown().entrySet()) {
                byTown = byTown.when(town.getKey(), town.getValue());
            }
            townAverage = byTown.otherwise(averages.country());
        }
        Expression<Double> count = cb.toDouble(room.<Integer>get("reviewCount"));
        Expression<Double> own = cb.prod(cb.coalesce(room.<Double>get("avgRating"), 0.0), count);
        return cb.toDouble(cb.quot(
                cb.sum(own, cb.prod(townAverage, (double) HonestRank.PRIOR_REVIEWS)),
                cb.sum(count, (double) HonestRank.PRIOR_REVIEWS)));
    }

    /** {@link HonestRank#score} in SQL: the published index is read by a subquery. */
    private Expression<Double> honestScore(CriteriaBuilder cb, CriteriaQuery<Room> query, Root<Room> room) {
        Subquery<Integer> index = query.subquery(Integer.class);
        Root<ListingHonestyReport> report = index.from(ListingHonestyReport.class);
        index.select(report.<Integer>get("honestyIndex"))
                .where(cb.equal(report.get("roomId"), room.get("id")),
                        cb.equal(report.get("status"), HonestyReportStatus.PUBLISHED));
        Expression<Double> bonus = cb.prod(cb.toDouble(cb.coalesce(index, 0)), honestRankWeight / 100.0);
        return cb.sum(bayesianRating(cb, room), bonus);
    }

    private Map<Long, Double> honestScores(List<Room> rooms) {
        if (rooms.isEmpty()) {
            return Map.of();
        }
        TownRatings averages = townRatings();
        Map<Long, Integer> indexes = new java.util.HashMap<>();
        entityManager.createQuery("SELECT r FROM ListingHonestyReport r WHERE r.status = :status AND r.roomId IN :ids",
                        ListingHonestyReport.class)
                .setParameter("status", HonestyReportStatus.PUBLISHED)
                .setParameter("ids", rooms.stream().map(Room::getId).toList())
                .getResultList().forEach(report -> indexes.put(report.getRoomId(), report.getHonestyIndex()));
        Map<Long, Double> scores = new java.util.HashMap<>();
        rooms.forEach(room -> scores.put(room.getId(), HonestRank.score(room.getAvgRating(), room.getReviewCount(),
                averages.of(room.getCity()), indexes.get(room.getId()), honestRankWeight)));
        return scores;
    }

    @Override
    public TownRatings townRatings() {
        // MySQL compares town names ignoring case, so the same key order is used here.
        Map<String, Double> byTown = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        double sum = 0;
        long count = 0;
        for (Object[] row : entityManager.createQuery("SELECT r.city, SUM(r.avgRating * r.reviewCount), SUM(r.reviewCount) "
                + "FROM Room r WHERE r.reviewCount > 0 AND r.avgRating IS NOT NULL AND r.moderationStatus = :approved "
                + "GROUP BY r.city", Object[].class).setParameter("approved", RoomModerationStatus.APPROVED).getResultList()) {
            double townSum = ((Number) row[1]).doubleValue();
            long townCount = ((Number) row[2]).longValue();
            sum += townSum;
            count += townCount;
            if (row[0] != null) {
                byTown.put((String) row[0], townSum / townCount);
            }
        }
        return new TownRatings(byTown, count == 0 ? 0 : sum / count);
    }

    private Predicate occupyingBooking(CriteriaBuilder cb, Root<Booking> bookingRoot) {
        Instant cutoff = Instant.now().minus(BookingStatus.PENDING_HOLD);
        return cb.or(
                cb.equal(bookingRoot.get("status"), BookingStatus.CONFIRMED),
                cb.and(
                        cb.equal(bookingRoot.get("status"), BookingStatus.PENDING_PAYMENT),
                        cb.greaterThan(bookingRoot.get("createdAt"), cutoff)
                )
        );
    }

    private record RoomDistance(Room room, double distanceKm) {
    }
}
