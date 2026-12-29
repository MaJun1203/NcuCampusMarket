package com.campustrade.controller;

import com.campustrade.common.Result;
import com.campustrade.dto.ReportSubmitDto;
import com.campustrade.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/report")
public class ReportController {

    @Autowired
    private ReportService reportService;

    @PostMapping
    public Result<?> submit(Authentication auth, @Valid @RequestBody ReportSubmitDto dto) {
        Long userId = (Long) auth.getPrincipal();
        reportService.submit(userId, dto);
        return Result.success();
    }
}
