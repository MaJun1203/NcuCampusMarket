package com.campustrade.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campustrade.entity.Transaction;
public interface TransactionMapper extends BaseMapper<Transaction> {
    @org.apache.ibatis.annotations.Select("SELECT COUNT(*) FROM `transaction` WHERE product_id=#{id} AND status IN ('PENDING','PAID')")
    int openOrders(Long id);
}
