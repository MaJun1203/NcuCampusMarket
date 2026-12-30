package com.campustrade.enums;
public enum TransactionStatusEnum {
    PENDING("待卖家确认"), ACCEPTED("待面交"), RECEIVED("待确认收货"), PAID("旧单待核实"), COMPLETED("已完成"), CANCELLED("已取消");
    private final String desc;
    TransactionStatusEnum(String d) { this.desc = d; }
    public String getDesc() { return desc; }
}
