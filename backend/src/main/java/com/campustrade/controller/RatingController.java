package com.campustrade.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campustrade.common.Result;
import com.campustrade.entity.Rating;
import com.campustrade.entity.Transaction;
import com.campustrade.mapper.RatingMapper;
import com.campustrade.mapper.TransactionMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/rating")
public class RatingController {

    @Autowired private RatingMapper ratingMapper;
    @Autowired private TransactionMapper transactionMapper;

    @PostMapping
    public Result<?> create(Authentication auth, @RequestBody Rating rating) {
        Long userId = (Long) auth.getPrincipal();
        if (rating.getTransactionId() == null) return Result.error(400, "缺少交易信息");
        if (rating.getScore() == null || rating.getScore() < 1 || rating.getScore() > 5) {
            return Result.error(400, "评分必须在 1 到 5 分之间");
        }

        Transaction transaction = transactionMapper.selectById(rating.getTransactionId());
        if (transaction == null) return Result.error(404, "交易不存在");
        if (!userId.equals(transaction.getBuyerId())) return Result.error(403, "只有买家可以评价");
        if (!"COMPLETED".equals(transaction.getStatus())) return Result.error(400, "交易完成后才能评价");

        Rating exist = ratingMapper.selectOne(new LambdaQueryWrapper<Rating>()
            .eq(Rating::getUserId, userId)
            .eq(Rating::getTransactionId, rating.getTransactionId()));
        if (exist != null) return Result.error(400, "已评价过此交易");

        rating.setId(null);
        rating.setUserId(userId);
        rating.setSellerId(transaction.getSellerId());
        ratingMapper.insert(rating);
        return Result.success();
    }

    @PutMapping("/{id}")
    public Result<?> update(Authentication auth, @PathVariable Long id, @RequestBody Rating rating) {
        Long userId = (Long) auth.getPrincipal();
        if (rating.getScore() == null || rating.getScore() < 1 || rating.getScore() > 5) {
            return Result.error(400, "评分必须在 1 到 5 分之间");
        }

        Rating exist = ratingMapper.selectById(id);
        if (exist == null) return Result.error(404, "评价不存在");
        if (!exist.getUserId().equals(userId)) return Result.error(403, "无权修改此评价");

        exist.setScore(rating.getScore());
        if (rating.getContent() != null) exist.setContent(rating.getContent());
        ratingMapper.updateById(exist);
        return Result.success();
    }

    @GetMapping("/seller/{sellerId}")
    public Result<Map<String, Object>> sellerStats(@PathVariable Long sellerId) {
        var ratings = ratingMapper.sellerRatings(sellerId);
        double average = ratings.stream().mapToInt(RatingMapper.SellerRating::score).average().orElse(0);
        Map<String, Object> data = Map.of(
                "count", ratings.size(),
                "avgScore", Math.round(average * 10) / 10.0,
                "detailRatings", ratings);
        return Result.success(data);
    }
}
