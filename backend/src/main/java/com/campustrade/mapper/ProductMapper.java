package com.campustrade.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campustrade.entity.Product;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;
import java.util.Map;

public interface ProductMapper extends BaseMapper<Product> {
    @Select("""
        SELECT p.status AS state, p.price AS price
        FROM product p JOIN category c ON c.id = p.category_id
        WHERE c.name = #{category} AND p.`condition` = #{condition}
          AND LOWER(REPLACE(p.title, ' ', '')) = #{title}
          AND (#{excludeId} IS NULL OR p.id != #{excludeId})
          AND p.price > 0
          AND ((p.status = 'SELLING' AND p.create_time >= DATE_SUB(NOW(), INTERVAL 90 DAY))
            OR (p.status = 'SOLD' AND EXISTS (
              SELECT 1 FROM `transaction` t WHERE t.product_id = p.id AND t.status = 'COMPLETED'
                AND t.update_time >= DATE_SUB(NOW(), INTERVAL 90 DAY))))
        ORDER BY p.update_time DESC, p.id DESC LIMIT 200
        """)
    List<Map<String,Object>> priceSamples(@Param("title") String title, @Param("category") String category,
        @Param("condition") String condition, @Param("excludeId") Long excludeId);
}
