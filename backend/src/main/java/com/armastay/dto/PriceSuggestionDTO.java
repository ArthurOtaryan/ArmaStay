package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PriceSuggestionDTO {

    private Long id;
    private Long roomId;
    private LocalDate stayDate;
    private BigDecimal basePrice;
    private BigDecimal multiplier;
    private Integer percent;
    private BigDecimal suggestedPrice;
    private String reasonText;
    private Long eventId;
    private String eventTitle;
    private LocalDate eventStartsOn;
    private Double eventKm;
    private String sourceUrl;
    private Boolean demoEvent;
    private String status;
}
