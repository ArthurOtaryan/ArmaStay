package com.armastay.pricing;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Thresholds of the price traffic light (pricing.fairness.*). Why each default is what it is: application.properties
 * and README.md. Everything here is deterministic; no model is involved.
 */
@Data
@Component
@ConfigurationProperties(prefix = "pricing.fairness")
public class PriceFairnessProperties {

    /** Off switch for the whole feature. */
    private boolean enabled = true;

    /** Fewer similar listings than this in the same city: widen the search to {@link #radiusKm}. */
    private int minComparables = 5;

    /** Radius for the wider search (km from the listing). */
    private double radiusKm = 25;

    /** Fewer similar listings than this even after widening: no market comparison ("not enough data"). */
    private int minMarket = 3;

    /** deviation ≤ yellow: GREEN; ≤ red: YELLOW; above: RED (0.10 = 10%). */
    private double yellow = 0.10;
    private double red = 0.30;

    /** At most this many calmer dates and cheaper similar listings in the answer. */
    private int maxCheaperDates = 2;
    private int maxCheaperListings = 3;
}
