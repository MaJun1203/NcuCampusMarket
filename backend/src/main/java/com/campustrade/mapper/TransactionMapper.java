package com.campustrade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campustrade.entity.Transaction;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.util.List;

public interface TransactionMapper extends BaseMapper<Transaction> {
    @Select("SELECT COUNT(*) FROM `transaction` WHERE product_id=#{id} AND status IN ('PENDING','ACCEPTED','RECEIVED','PAID')")
    int openOrders(Long id);

    @Select("""
        SELECT COUNT(*) FROM `transaction`
        WHERE (seller_id=#{uid} AND status IN ('PENDING','PAID'))
           OR (buyer_id=#{uid} AND status='RECEIVED')
           OR ((seller_id=#{uid} OR buyer_id=#{uid}) AND status='ACCEPTED'
               AND meetup_at <= UNIX_TIMESTAMP())
        """)
    int reminders(@Param("uid") Long uid);

    @Select("SELECT UNIX_TIMESTAMP()")
    long nowSeconds();

    @Select("""
        SELECT id FROM `transaction`
        WHERE status='PENDING' AND reservation_deadline <= UNIX_TIMESTAMP() AND id > #{after}
        ORDER BY id LIMIT 100
        """)
    List<Long> overdue(@Param("after") long after);

    @Update("""
        UPDATE `transaction` SET status='CANCELLED', cancel_reason='TIMEOUT', update_time=CURRENT_TIMESTAMP
        WHERE id=#{id} AND status='PENDING' AND reservation_deadline <= UNIX_TIMESTAMP()
        """)
    int expire(Long id);
}
