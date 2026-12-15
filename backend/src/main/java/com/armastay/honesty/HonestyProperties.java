package com.armastay.honesty;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Thresholds of {@link HonestyAggregator} (honesty.*). The reasons for each default are in application.properties
 * and README.md: the rules are built to avoid accusing an honest host on one angry review.
 */
@Data
@Component
@ConfigurationProperties(prefix = "honesty")
public class HonestyProperties {

    /** Age (days) at which a review counts half: w = 0.5^(age / halfLifeDays). */
    private double halfLifeDays = 365;

    /** Fewer supporting + contradicting reviews than this: NO_DATA. */
    private int minMentions = 2;

    /** At least this many contradicting reviews (count, not weight) for CONTRADICTED. */
    private int minContradictions = 2;

    /** And at least this weighted share of contradicting reviews: C / (S + C). */
    private double contradictionShare = 0.6;

    /** Days the host sees a new flag before guests do (HON-5). */
    private int hostGraceDays = 14;

    /** Contradicting quotes shown to guests per promise. */
    private int guestQuotes = 2;
}
