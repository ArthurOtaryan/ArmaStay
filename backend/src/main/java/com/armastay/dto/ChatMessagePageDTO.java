package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatMessagePageDTO {

    private List<ChatMessageDTO> messages;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
}
