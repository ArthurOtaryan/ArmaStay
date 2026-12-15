package com.armastay.service.interfaces;

import com.armastay.dto.Response;

public interface IHostThreadService {

    Response openForRoom(String userEmail, Long roomId);

    Response list(String userEmail);

    Response messages(String userEmail, Long threadId, Integer page, Integer size);

    Response send(String userEmail, Long threadId, String content);
}
