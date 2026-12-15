package com.armastay.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SendHostThreadMessageRequest {

    @NotBlank(message = "Message content is required")
    private String content;
}
