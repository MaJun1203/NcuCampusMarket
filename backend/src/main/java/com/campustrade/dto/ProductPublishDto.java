package com.campustrade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductPublishDto {
    @NotBlank(message = "请输入商品标题")
    private String title;
    private String description;
    @NotNull(message = "请输入商品价格")
    @jakarta.validation.constraints.DecimalMin("0.01")
    @jakarta.validation.constraints.Digits(integer=8, fraction=2)
    private BigDecimal price;
    private BigDecimal originalPrice;
    @NotNull(message = "请选择商品分类")
    private Long categoryId;
    private String condition;
    private String images;
}
