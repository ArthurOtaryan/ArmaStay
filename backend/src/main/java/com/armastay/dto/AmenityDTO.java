package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A ticked amenity on a listing: catalog code and the host's optional detail (FREE, 100, ALL_ROOMS). */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AmenityDTO {
    private String code;
    private String detail;
}
