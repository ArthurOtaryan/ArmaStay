package com.armastay.pricing;

import com.armastay.entity.Event;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Host price suggestion for one listing and one night (deterministic, coefficients in properties):
 * <pre>
 * raw        = k × Σ impact_e × (0.5 + 0.5 × (1 − freeShare))   // fewer free places → stronger effect
 * multiplier = 1 + clamp(raw, 0, cap), rounded to step (0.05)
 * </pre>
 * impact_e comes from {@link EventImpact} (popularity, scope, attendance, distance within R).
 * freeShare is the share of listings of the same kind in the same city still free that night (0..1).
 * The cap (default 0.40) limits how far an event can push a price; the host always decides.
 */
@Component
public class EventDemandPricing {

    /** Multiplier for the night and the event that contributes most (for the reason text). */
    public record NightSuggestion(BigDecimal multiplier, Event mainEvent, double mainEventKm, double raw) {
        public boolean raisesPrice() {
            return multiplier.compareTo(BigDecimal.ONE) > 0;
        }
    }

    private final EventImpact eventImpact;
    private final double k;
    private final double cap;
    private final double step;

    public EventDemandPricing(
            EventImpact eventImpact,
            @Value("${events.pricing.k:0.5}") double k,
            @Value("${events.pricing.cap:0.40}") double cap,
            @Value("${events.pricing.step:0.05}") double step
    ) {
        this.eventImpact = eventImpact;
        this.k = k;
        this.cap = cap;
        this.step = step;
    }

    public NightSuggestion forNight(List<Event> events, double latitude, double longitude, LocalDate night, double freeShare) {
        double sum = 0;
        Event main = null;
        double mainImpact = 0;
        double mainKm = Double.NaN;
        for (Event event : events) {
            if (!eventImpact.coversNight(event, night)) {
                continue;
            }
            double km = eventImpact.distanceKm(event, latitude, longitude);
            double impact = eventImpact.impact(event, km);
            sum += impact;
            if (impact > mainImpact) {
                mainImpact = impact;
                main = event;
                mainKm = km;
            }
        }
        double free = Math.max(0, Math.min(1, freeShare));
        double raw = k * sum * (0.5 + 0.5 * (1 - free));
        double clamped = Math.max(0, Math.min(cap, raw));
        BigDecimal multiplier = BigDecimal.valueOf(Math.round((1 + clamped) / step) * step).setScale(2, RoundingMode.HALF_UP);
        return new NightSuggestion(multiplier, main, mainKm, raw);
    }

    /** base × multiplier, in cents precision. */
    public static BigDecimal price(BigDecimal base, BigDecimal multiplier) {
        return base.multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
    }
}
