package com.armastay.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ImageReorderRequest {

    private List<ImageOrderItem> images = new ArrayList<>();
}
