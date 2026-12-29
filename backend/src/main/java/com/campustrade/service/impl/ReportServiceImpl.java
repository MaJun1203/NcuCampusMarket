package com.campustrade.service.impl;

import com.campustrade.dto.ReportSubmitDto;
import com.campustrade.entity.Product;
import com.campustrade.entity.Report;
import com.campustrade.mapper.ProductMapper;
import com.campustrade.mapper.ReportMapper;
import com.campustrade.service.ReportService;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ReportServiceImpl implements ReportService {

    @Autowired
    private ReportMapper reportMapper;

    @Autowired
    private ProductMapper productMapper;

    @Override
    public void submit(Long userId, ReportSubmitDto dto) {
        Product product = productMapper.selectById(dto.getProductId());
        if (product == null) {
            throw new RuntimeException("商品不存在");
        }

        Report report = new Report();
        BeanUtils.copyProperties(dto, report);
        report.setUserId(userId);
        report.setStatus("PENDING");
        reportMapper.insert(report);
    }
}
