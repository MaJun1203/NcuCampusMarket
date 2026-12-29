package com.campustrade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campustrade.entity.Product;
import com.campustrade.entity.Rating;
import com.campustrade.entity.Transaction;
import com.campustrade.mapper.CategoryMapper;
import com.campustrade.mapper.ProductMapper;
import com.campustrade.mapper.RatingMapper;
import com.campustrade.mapper.TransactionMapper;
import com.campustrade.mapper.UserMapper;
import com.campustrade.service.TransactionService;
import com.campustrade.vo.TransactionDetailVo;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TransactionServiceImpl implements TransactionService {

    @Autowired private com.campustrade.service.PurchaseGate gate;
    @Autowired private TransactionMapper transactionMapper;
    @Autowired private ProductMapper productMapper;
    @Autowired private UserMapper userMapper;
    @Autowired private CategoryMapper categoryMapper;
    @Autowired private RatingMapper ratingMapper;

    @Override
    @Transactional
    public Long create(Long buyerId, Long productId) {
        gate.enter(productId);
        // Conditional write acquires the row lock until order insertion commits.
        if (productMapper.reserve(productId, buyerId) != 1)
            throw new IllegalStateException("商品已被购买、不可售或属于自己");
        Product product = productMapper.selectById(productId);
        Transaction tx = new Transaction();
        tx.setProductId(productId);
        tx.setSellerId(product.getUserId());
        tx.setBuyerId(buyerId);
        tx.setStatus("PENDING");
        tx.setProductPrice(product.getPrice());
        tx.setProductTitle(product.getTitle());
        tx.setProductCondition(product.getCondition());
        tx.setProductCategoryId(product.getCategoryId());
        tx.setProductImages(product.getImages());
        if (transactionMapper.insert(tx) != 1) throw new IllegalStateException("订单创建失败");
        return tx.getId();
    }

    @Override
    @Transactional
    public void updateStatus(Long userId, Long transactionId, String status) {
        Transaction tx = transactionMapper.selectById(transactionId);
        if (tx == null) throw new IllegalArgumentException("交易不存在");
        boolean buyer = tx.getBuyerId().equals(userId);
        boolean seller = tx.getSellerId().equals(userId);
        String expected = switch (status) {
            case "CANCELLED" -> buyer || seller ? "PENDING" : null;
            case "PAID" -> buyer ? "PENDING" : null;
            case "COMPLETED" -> buyer ? "PAID" : null;
            default -> null;
        };
        if (expected == null) throw new IllegalArgumentException("无权执行该交易操作");
        // Always lock product before order, including cancellation.
        productMapper.lockListing(tx.getProductId());
        var change = new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Transaction>()
                .eq(Transaction::getId, transactionId).eq(Transaction::getStatus, expected)
                .set(Transaction::getStatus, status).setSql("update_time=CURRENT_TIMESTAMP");
        if (transactionMapper.update(null, change) != 1)
            throw new IllegalStateException("交易状态已变化，请刷新");
        if ("CANCELLED".equals(status) && productMapper.release(tx.getProductId()) != 1)
            throw new IllegalStateException("商品状态异常，取消失败");
    }

    @Override
    public IPage<Transaction> getMyTransactions(Long userId, int page, int pageSize) {
        Page<Transaction> p = new Page<>(page, pageSize);
        return transactionMapper.selectPage(p,
            new LambdaQueryWrapper<Transaction>()
                .eq(Transaction::getBuyerId, userId)
                .or()
                .eq(Transaction::getSellerId, userId)
                .orderByDesc(Transaction::getCreateTime));
    }

    @Override
    public Transaction getDetail(Long id) {
        return transactionMapper.selectById(id);
    }

    @Override
    public TransactionDetailVo getDetailWithInfo(Long id, Long currentUserId) {
        Transaction t = transactionMapper.selectById(id);
        if (t == null) throw new RuntimeException("交易不存在");
        if (!t.getBuyerId().equals(currentUserId) && !t.getSellerId().equals(currentUserId)) {
            throw new RuntimeException("无权查看该交易");
        }

        TransactionDetailVo vo = new TransactionDetailVo();
        BeanUtils.copyProperties(t, vo);

        // Determine role
        if (t.getBuyerId().equals(currentUserId)) {
            vo.setMyRole("买家");
        } else if (t.getSellerId().equals(currentUserId)) {
            vo.setMyRole("卖家");
        } else {
            vo.setMyRole("未知");
        }

        // Product info
        Product product = productMapper.selectById(t.getProductId());
        if (product != null) {
            vo.setProductDescription(product.getDescription());
            vo.setProductOriginalPrice(product.getOriginalPrice());
            if (t.getProductTitle() == null) {
                vo.setProductTitle(product.getTitle());
                vo.setProductImages(product.getImages());
            }
            if (t.getProductCategoryId() != null) {
                var cat = categoryMapper.selectById(t.getProductCategoryId());
                if (cat != null) vo.setProductCategoryName(cat.getName());
            }
        }

        // Seller info
        var seller = userMapper.selectById(t.getSellerId());
        if (seller != null) {
            vo.setSellerNickname(seller.getNickname());
            vo.setSellerAvatar(seller.getAvatar());
        }

        // Rating info (only for completed transactions)
        if ("COMPLETED".equals(t.getStatus())) {
            Rating rating = ratingMapper.selectOne(
                new LambdaQueryWrapper<Rating>()
                    .eq(Rating::getTransactionId, t.getId())
                    .eq(Rating::getUserId, currentUserId));
                    vo.setMyRating(rating != null ? rating.getScore() : null);
                    vo.setMyRatingId(rating != null ? rating.getId() : null);
                    vo.setMyRatingContent(rating != null ? rating.getContent() : null);

            List<Rating> sellerRatings = ratingMapper.selectList(
                new LambdaQueryWrapper<Rating>()
                    .eq(Rating::getSellerId, t.getSellerId()));
            double avgScore = sellerRatings.stream().mapToInt(Rating::getScore).average().orElse(0);
            vo.setSellerAvgRating(Math.round(avgScore * 10) / 10.0);
            vo.setSellerRatingCount(sellerRatings.size());
        }

        return vo;
    }
}
