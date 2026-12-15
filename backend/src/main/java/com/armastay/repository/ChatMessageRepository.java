package com.armastay.repository;

import com.armastay.entity.ChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    Page<ChatMessage> findByConversationIdOrderByIdAsc(Long conversationId, Pageable pageable);

    List<ChatMessage> findByConversationIdOrderByIdDesc(Long conversationId, Pageable pageable);
}
