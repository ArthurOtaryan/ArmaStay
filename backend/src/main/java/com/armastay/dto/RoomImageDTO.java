package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RoomImageDTO {

    private Long id;
    private String url;
    private Integer displayOrder;

    @JsonProperty("isPrimary")
    private boolean primary;
}
