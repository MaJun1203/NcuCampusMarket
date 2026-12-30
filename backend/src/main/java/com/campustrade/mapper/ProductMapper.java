package com.campustrade.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campustrade.entity.Product;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.util.List;
import java.util.Map;

public interface ProductMapper extends BaseMapper<Product> {
    @Update("UPDATE product SET status='RESERVED',update_time=CURRENT_TIMESTAMP " +
            "WHERE id=#{id} AND status='SELLING' AND user_id != #{buyer} AND price > 0")
    int reserve(@Param("id") Long id, @Param("buyer") Long buyer);

    @Update("UPDATE product SET status='SELLING',update_time=CURRENT_TIMESTAMP WHERE id=#{id} AND status='RESERVED'")
    int release(Long id);

    @Update("UPDATE product SET status='SOLD',update_time=CURRENT_TIMESTAMP WHERE id=#{id} AND status='RESERVED'")
    int completeSale(Long id);

    @Update("UPDATE product SET view_count=COALESCE(view_count,0)+1, update_time=update_time WHERE id=#{id}")
    int recordView(Long id);

    @Select("SELECT status FROM product WHERE id=#{id} FOR UPDATE")
    String lockStatus(Long id);

    @Select("""
        SELECT state, price FROM (
          SELECT 'SELLING' AS state,p.price AS price,p.create_time AS observed,p.id AS item
          FROM product p JOIN category c ON c.id=p.category_id
          WHERE c.name=#{category} AND p.`condition`=#{condition}
            AND LOWER(REGEXP_REPLACE(p.title,'[ _　-]+',''))=#{title} AND p.status='SELLING'
            AND p.create_time >= TIMESTAMPADD(DAY, -90, CURRENT_TIMESTAMP)
          UNION ALL
          SELECT 'SOLD',t.product_price,t.update_time,t.product_id
          FROM `transaction` t JOIN category c ON c.id=t.product_category_id
          WHERE c.name=#{category} AND t.product_condition=#{condition}
            AND LOWER(REGEXP_REPLACE(t.product_title,'[ _　-]+',''))=#{title} AND t.status='COMPLETED'
            AND t.update_time >= TIMESTAMPADD(DAY, -90, CURRENT_TIMESTAMP)
        ) samples WHERE price>0 AND (#{excludeId} IS NULL OR item != #{excludeId})
        ORDER BY observed DESC,item DESC LIMIT 200
        """)
    List<Map<String,Object>> priceSamples(@Param("title") String title, @Param("category") String category,
        @Param("condition") String condition, @Param("excludeId") Long excludeId);
}
