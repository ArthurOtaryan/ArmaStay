package com.armastay.pricing;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Weights of the event demand model (events.demand.*). Defaults and their reasons are in README.md:
 * popularity is the strongest factor, the audience scope says how many come from elsewhere (and need a bed),
 * the stated attendance scales a big stadium show above a club night, and the effect fades linearly with distance.
 */
@Data
@Component
@ConfigurationProperties(prefix = "events.demand")
public class EventImpactProperties {

    /** Radius R in km; an event further away has no effect (distanceDecay = max(0, 1 − km / R)). */
    private double radiusKm = 30;

    /** Weight for popularity 1..5 (index 0 = popularity 1). */
    private List<Double> popularityWeights = List.of(0.1, 0.25, 0.5, 0.8, 1.0);

    private Map<String, Double> scopeWeights = Map.of(
            "LOCAL", 0.6, "NATIONAL", 0.8, "DIASPORA", 0.9, "INTERNATIONAL", 1.0);

    /** Attendance thresholds (ascending) and weights; unknown attendance counts as {@link #unknownSizeWeight}. */
    private List<Integer> sizeThresholds = List.of(500, 2000, 10000);
    private List<Double> sizeWeights = List.of(0.6, 0.8, 1.0, 1.2);
    private double unknownSizeWeight = 1.0;

    /** Score from which the signal is ELEVATED / HIGH. */
    private double elevatedThreshold = 0.25;
    private double highThreshold = 0.6;

    /** Nights before the event that count too (guests arrive the evening before). */
    private int daysBefore = 1;
}
