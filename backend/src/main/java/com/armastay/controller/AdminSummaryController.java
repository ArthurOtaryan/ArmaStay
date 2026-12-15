package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.service.implementations.AdminSummaryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/summary")
public class AdminSummaryController {

    private final AdminSummaryService adminSummaryService;

    public AdminSummaryController(AdminSummaryService adminSummaryService) {
        this.adminSummaryService = adminSummaryService;
    }

    @GetMapping
    public Response summary() {
        return adminSummaryService.summary();
    }
}
