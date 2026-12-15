package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.armastay.entity.ChatMessageRole;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatMessageDTO {

    private Long id;
    private Long conversationId;
    private ChatMessageRole role;
    private String content;
    private String toolName;
    private LocalDateTime createdAt;
}
