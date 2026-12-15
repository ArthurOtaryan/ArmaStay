package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EventDTO {

    private Long id;
    private String title;
    private String category;
    private LocalDate startsOn;
    private LocalDate endsOn;
    private String city;
    private String venueName;
    private Double latitude;
    private Double longitude;
    private Boolean venueApproximate;
    private Integer expectedAttendance;
    private String audienceScope;
    private Integer popularity;
    private BigDecimal extractionConfidence;
    private String popularityReason;
    private String sourceName;
    private String sourceUrl;
    private String sourceExcerpt;
    private String status;
    private Boolean demo;
    /** Dates before the first reschedule; null if the event was never moved. */
    private LocalDate originalStartsOn;
    private LocalDate originalEndsOn;
    private java.time.LocalDateTime statusChangedAt;
    private String statusReason;
    /** The collector no longer finds this event at its source since this date (a hint, not a status). */
    private LocalDate missingFromSourceSince;
}
