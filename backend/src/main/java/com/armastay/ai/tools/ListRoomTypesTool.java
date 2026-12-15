package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.service.interfaces.IRoomService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class ListRoomTypesTool implements AiTool {

    @Autowired
    private IRoomService roomService;

    @Override
    public String getName() {
        return AiToolNames.LIST_ROOM_TYPES;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("roomTypes", roomService.getAllRoomTypes());
            return AiToolResult.success(getName(), "successful", data);
        } catch (Exception exception) {
            return AiToolResult.failure(getName(), "Failed to list room types", "SERVICE_ERROR");
        }
    }
}
