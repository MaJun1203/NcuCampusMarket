package com.campustrade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReportSubmitDto {
    @NotNull(message = "请选择举报商品")
    private Long productId;
    @NotBlank(message = "请填写举报原因")
    private String reason;
    private String description;
}
