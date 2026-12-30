package com.campustrade.enums;
public enum ProductStatusEnum {
    SELLING("出售中"), RESERVED("已预约"), SOLD("已卖出"), TAKEN_DOWN("已下架"), BLOCKED("违规下架");
    private final String desc;
    ProductStatusEnum(String d) { this.desc = d; }
    public String getDesc() { return desc; }
}
