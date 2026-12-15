package com.armastay.trust;

import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Settings of the review trust layer (trust.*). Why each default is what it is: application.properties. */
@Data
@Component
@ConfigurationProperties(prefix = "trust")
public class TrustProperties {

    /** Off = every review counts fully and alone, as before task 07b. */
    private boolean enabled = true;

    /** Secret salt of the hashes (TRUST_HASH_SALT). Blank = no signals are collected at all. */
    @ToString.Exclude
    private String hashSalt = "";

    private int retentionDays = 365;

    /** A device hash used by more accounts than this is a popular browser, not a link. */
    private int commonDeviceAccounts = 5;

    private double competitorRadiusKm = 10;
    private int newAccountDays = 30;
    private double newAccountFactor = 0.6;
    private double firstStayFactor = 0.8;
    private int serialMinReviews = 3;
    private double serialNegativeShare = 0.8;
    private double serialFactor = 0.5;
    private double minWeight = 0.3;

    private int burstWindowDays = 7;
    private int burstMinNegatives = 3;
    private double burstFactor = 3;
    private int burstBaselineDays = 90;

    /** Disputes a host may open per listing in 30 days. */
    private int disputesPerMonth = 3;
}
