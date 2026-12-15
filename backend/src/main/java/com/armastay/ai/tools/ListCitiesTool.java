package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.entity.StayTag;
import com.armastay.service.interfaces.IRoomService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class ListCitiesTool implements AiTool {

    @Autowired
    private IRoomService roomService;
    @Autowired
    private CityGeoCatalog cityGeoCatalog;

    @Override
    public String getName() {
        return AiToolNames.LIST_CITIES;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("cities", roomService.getAllCities());
            data.put("marzes", cityGeoCatalog.marzes());
            data.put("stayTags", java.util.Arrays.stream(StayTag.values()).map(Enum::name).toList());
            data.put("cityStay", cityGeoCatalog.profiles().stream().map(profile -> {
                java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                row.put("city", profile.name());
                row.put("marz", profile.marz());
                row.put("stayTags", profile.stayTags().stream().map(Enum::name).toList());
                return row;
            }).toList());
            return AiToolResult.success(getName(), "successful", data);
        } catch (Exception exception) {
            return AiToolResult.failure(getName(), "Failed to list cities", "SERVICE_ERROR");
        }
    }
}
