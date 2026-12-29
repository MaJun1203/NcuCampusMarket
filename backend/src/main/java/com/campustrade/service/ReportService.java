package com.campustrade.service;

import com.campustrade.dto.ReportSubmitDto;

public interface ReportService {
    void submit(Long userId, ReportSubmitDto dto);
}
