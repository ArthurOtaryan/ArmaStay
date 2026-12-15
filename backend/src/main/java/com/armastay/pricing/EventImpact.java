package com.armastay.pricing;

import com.armastay.ai.support.GeoDistance;
import com.armastay.entity.Event;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * impact_e = popularityWeight(popularity) × scopeWeight(audience_scope) × sizeWeight(expected_attendance) × distanceDecay(km)
 * for a night d with starts_on − daysBefore ≤ d ≤ ends_on. Deterministic: the model never computes numbers.
 */
@Component
public class EventImpact {

    private final EventImpactProperties properties;

    public EventImpact(EventImpactProperties properties) {
        this.properties = properties;
    }

    public EventImpactProperties properties() {
        return properties;
    }

    /** Whether the night of {@code date} is affected by the event at all. */
    public boolean coversNight(Event event, LocalDate date) {
        return !date.isBefore(event.getStartsOn().minusDays(properties.getDaysBefore())) && !date.isAfter(event.getEndsOn());
    }

    /** km from (lat, lon) to the event, or empty-like NaN when the event has no coordinates. */
    public double distanceKm(Event event, double latitude, double longitude) {
        if (event.getLatitude() == null || event.getLongitude() == null) {
            return Double.NaN;
        }
        return GeoDistance.km(latitude, longitude, event.getLatitude(), event.getLongitude());
    }

    /** impact_e for a place at {@code km} from the event (0 outside the radius or without coordinates). */
    public double impact(Event event, double km) {
        if (Double.isNaN(km)) {
            return 0;
        }
        double decay = Math.max(0, 1 - km / properties.getRadiusKm());
        return popularityWeight(event.getPopularity()) * scopeWeight(event) * sizeWeight(event.getExpectedAttendance()) * decay;
    }

    double popularityWeight(Integer popularity) {
        int index = Math.max(1, Math.min(5, popularity == null ? 1 : popularity)) - 1;
        return properties.getPopularityWeights().get(index);
    }

    double scopeWeight(Event event) {
        String scope = event.getAudienceScope() == null ? "LOCAL" : event.getAudienceScope().name();
        return properties.getScopeWeights().getOrDefault(scope, 0.6);
    }

    double sizeWeight(Integer attendance) {
        if (attendance == null) {
            return properties.getUnknownSizeWeight();
        }
        for (int index = 0; index < properties.getSizeThresholds().size(); index++) {
            if (attendance < properties.getSizeThresholds().get(index)) {
                return properties.getSizeWeights().get(index);
            }
        }
        return properties.getSizeWeights().get(properties.getSizeWeights().size() - 1);
    }
}
