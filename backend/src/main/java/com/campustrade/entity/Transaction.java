package com.campustrade.entity;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;
@Data
@TableName("transaction")
public class Transaction {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long productId;
    private Long sellerId;
    private Long buyerId;
    private String status;
    private Long reservationDeadline;
    private String cancelReason;
    private Long meetupAt;
    private String meetupPlace;
    @TableField(exist = false)
    private Long serverTime;
    private java.math.BigDecimal productPrice;
    private String productTitle;
    private String productImages;
    private String productCondition;
    private Long productCategoryId;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
