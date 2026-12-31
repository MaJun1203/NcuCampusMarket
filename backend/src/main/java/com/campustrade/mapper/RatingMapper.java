package com.campustrade.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campustrade.entity.Rating;
import org.apache.ibatis.annotations.Select;
import java.util.List;

public interface RatingMapper extends BaseMapper<Rating> {
    record SellerRating(Long transactionId, Long productId, String content, int score, int count) {}

    // Each transaction has at most one rating. Preserve ratings even if the order is missing.
    @Select("""
        SELECT r.transaction_id, t.product_id, r.content, r.score, 1 AS rating_count
        FROM rating r LEFT JOIN `transaction` t ON t.id = r.transaction_id
        WHERE r.seller_id = #{sellerId}
        """)
    List<SellerRating> sellerRatings(Long sellerId);
}
