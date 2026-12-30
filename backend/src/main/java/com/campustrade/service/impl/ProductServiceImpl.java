package com.campustrade.service.impl;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campustrade.dto.ProductPublishDto;
import com.campustrade.dto.ProductSearchDto;
import com.campustrade.entity.Category;
import com.campustrade.entity.Favorite;
import com.campustrade.entity.Product;
 import com.campustrade.entity.User;
 import com.campustrade.entity.Transaction;
import com.campustrade.mapper.CategoryMapper;
import com.campustrade.mapper.FavoriteMapper;
import com.campustrade.mapper.TransactionMapper;
import com.campustrade.mapper.ProductMapper;
import com.campustrade.mapper.UserMapper;
import com.campustrade.service.ProductService;
import com.campustrade.vo.ProductDetailVo;
import com.campustrade.vo.ProductListVo;
import com.campustrade.vo.PublicProfile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.campustrade.service.CampusEmail;
import org.springframework.util.StringUtils;
import java.util.stream.Collectors;
@Service
public class ProductServiceImpl implements ProductService {
    @Autowired private ProductMapper productMapper;
    @Autowired private CategoryMapper categoryMapper;
    @Autowired private UserMapper userMapper;
    @Autowired private CampusEmail campus;
    @Autowired private FavoriteMapper favoriteMapper;
    @Autowired
    private TransactionMapper transactionMapper;
    @Override
    public Long publish(Long userId, ProductPublishDto dto) {
        campus.requireVerified(userId);
        Product product = new Product();
        BeanUtils.copyProperties(dto, product);
        product.setUserId(userId);
        product.setStatus("SELLING");
        product.setViewCount(0);
        productMapper.insert(product);
        return product.getId();
    }
    @Override
    @Transactional
    public void update(Long userId, Long productId, ProductPublishDto dto) {
        Product product = editable(productId);
        if (!product.getUserId().equals(userId)) throw new RuntimeException("无权操作");
        BeanUtils.copyProperties(dto, product);
        product.setId(productId);
        productMapper.updateById(product);
    }
    @Override
    @Transactional
    public void delete(Long userId, Long productId) {
        Product product = editable(productId);
        if (!product.getUserId().equals(userId)) throw new RuntimeException("无权操作");
        productMapper.deleteById(productId);
    }
    @Override
    public ProductDetailVo getDetail(Long productId, Long currentUserId) {
        Product product = productMapper.selectById(productId);
        if (product == null) throw new RuntimeException("商品不存在");
        if ("BLOCKED".equals(product.getStatus()) && !product.getUserId().equals(currentUserId)) {
            User viewer = currentUserId == null ? null : userMapper.selectById(currentUserId);
            if (viewer == null || !"ADMIN".equals(viewer.getRole())) throw new IllegalStateException("商品已被管理员下架");
        }
        productMapper.recordView(productId);
        product.setViewCount(product.getViewCount() == null ? 1 : product.getViewCount() + 1);
        ProductDetailVo vo = new ProductDetailVo();
        BeanUtils.copyProperties(product, vo);
        Category category = categoryMapper.selectById(product.getCategoryId());
        if (category != null) {
            vo.setCategoryName(category.getName());
            vo.setCategoryId(category.getId());
        }
        User seller = userMapper.selectById(product.getUserId());
        if (seller != null) {
            vo.setSeller(new PublicProfile(seller.getId(), seller.getNickname(), seller.getAvatar(), seller.getCreateTime(), campus.verified(seller.getId())));
        }
        if (currentUserId != null) {
            Long count = favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, currentUserId).eq(Favorite::getProductId, productId));
            vo.setFavorited(count > 0);
        }
        return vo;
    }
    @Override
    public IPage<ProductListVo> getList(ProductSearchDto dto) {
        Page<Product> page = new Page<>(dto.getPage(), dto.getPageSize());
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<Product>()
            .eq(Product::getStatus, "SELLING");
        if (StringUtils.hasText(dto.getKeyword())) {
            wrapper.and(w -> w.like(Product::getTitle, dto.getKeyword())
                .or().like(Product::getDescription, dto.getKeyword()));
        }
        if (dto.getCategoryId() != null) wrapper.eq(Product::getCategoryId, dto.getCategoryId());
        if (dto.getUserId() != null) wrapper.eq(Product::getUserId, dto.getUserId());
        if (StringUtils.hasText(dto.getCondition())) wrapper.eq(Product::getCondition, dto.getCondition());
        if (dto.getMinPrice() != null) wrapper.ge(Product::getPrice, dto.getMinPrice());
        if (dto.getMaxPrice() != null) wrapper.le(Product::getPrice, dto.getMaxPrice());
        if ("price".equals(dto.getSortBy())) {
            wrapper.orderBy(true, "asc".equals(dto.getSortOrder()), Product::getPrice);
        } else {
            wrapper.orderByDesc(Product::getCreateTime);
        }
        IPage<Product> productPage = productMapper.selectPage(page, wrapper);
        return toListings(productPage, true);
    }

    private IPage<ProductListVo> toListings(IPage<Product> productPage, boolean includeSeller) {
        IPage<ProductListVo> voPage = new Page<>(productPage.getCurrent(), productPage.getSize(), productPage.getTotal());
        var rows = productPage.getRecords();
        if (rows.isEmpty()) return voPage;
        var categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .select(Category::getId, Category::getName)
                .in(Category::getId, rows.stream().map(Product::getCategoryId).distinct().toList()))
                .stream().collect(Collectors.toMap(Category::getId, c -> c));
        java.util.Map<Long,User> sellers = includeSeller
                ? userMapper.selectList(new LambdaQueryWrapper<User>()
                    .select(User::getId, User::getNickname)
                    .in(User::getId, rows.stream().map(Product::getUserId).distinct().toList()))
                    .stream().collect(Collectors.toMap(User::getId, u -> u))
                : java.util.Map.of();
        voPage.setRecords(productPage.getRecords().stream().map(p -> {
            ProductListVo vo = new ProductListVo();
            BeanUtils.copyProperties(p, vo);
            if (p.getImages() != null && !p.getImages().isEmpty()) {
                vo.setImages(p.getImages().split(",")[0]);
            }
            Category cat = categories.get(p.getCategoryId());
            if (cat != null) vo.setCategoryName(cat.getName());
            User seller = sellers.get(p.getUserId());
            if (seller != null) vo.setSellerNickname(seller.getNickname());
            return vo;
        }).collect(Collectors.toList()));
        return voPage;
    }
    @Override
    public IPage<ProductListVo> getMyProducts(Long userId, int pageNum, int pageSize) {
        Page<Product> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<Product>()
            .eq(Product::getUserId, userId).orderByDesc(Product::getCreateTime);
        IPage<Product> productPage = productMapper.selectPage(page, wrapper);
        return toListings(productPage, false);
    }
    @Override
    public IPage<ProductListVo> getSoldBySeller(Long sellerId, int pageNum, int pageSize) {
        Page<Transaction> txPage = new Page<>(pageNum, pageSize);
        IPage<Transaction> completedTxPage = transactionMapper.selectPage(txPage,
            new LambdaQueryWrapper<Transaction>()
                .eq(Transaction::getSellerId, sellerId)
                .eq(Transaction::getStatus, "COMPLETED")
                .orderByDesc(Transaction::getCreateTime));
        IPage<ProductListVo> voPage = new Page<>(txPage.getCurrent(), txPage.getSize(), txPage.getTotal());
        voPage.setRecords(completedTxPage.getRecords().stream().map(tx -> {
            Product p = productMapper.selectById(tx.getProductId());
            ProductListVo vo = new ProductListVo();
            if (p != null) {
                BeanUtils.copyProperties(p, vo);
                com.campustrade.entity.Category cat = categoryMapper.selectById(p.getCategoryId());
                if (cat != null) vo.setCategoryName(cat.getName());
            }
            vo.setPrice(tx.getProductPrice());
            if (tx.getProductTitle() != null) {
                vo.setTitle(tx.getProductTitle());
                vo.setImages(tx.getProductImages());
                vo.setCondition(tx.getProductCondition());
            }
            return vo;
        }).collect(java.util.stream.Collectors.toList()));
        return voPage;
    }

    @Override
    @Transactional
    public void updateStatus(Long userId, Long productId, String status) {
        Product product = editable(productId);
        if (!product.getUserId().equals(userId)) throw new RuntimeException("无权操作");
        if ("SELLING".equals(status)) campus.requireVerified(userId);
        changeStatus(product, status);
    }

    @Override
    @Transactional
    public void moderateStatus(Long id, String status) {
        String current = productMapper.lockStatus(id);
        if (current == null) throw new IllegalArgumentException("商品不存在");
        String next;
        if ("BLOCKED".equals(status) || "TAKEN_DOWN".equals(status)) {
            if ("BLOCKED".equals(current)) return;
            next = "BLOCKED";
        } else if ("UNBLOCK".equals(status) && "BLOCKED".equals(current)) {
            if (transactionMapper.openOrders(id) > 0) throw new IllegalStateException("请等预约结束后再解除下架");
            next = "TAKEN_DOWN";
        } else {
            throw new IllegalStateException("管理员只能下架违规商品或解除下架");
        }
        var update = new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Product>()
                .eq(Product::getId, id).set(Product::getStatus, next);
        if (productMapper.update(null, update) != 1) throw new IllegalStateException("下架状态更新失败");
    }

    private Product editable(Long id) {
        String status = productMapper.lockStatus(id);
        if (status == null) throw new IllegalArgumentException("商品不存在");
        if ("BLOCKED".equals(status)) throw new IllegalStateException("商品已被管理员下架");
        if (transactionMapper.openOrders(id) > 0) throw new IllegalStateException("商品有进行中的交易，暂不能修改");
        return productMapper.selectById(id);
    }

    private void changeStatus(Product product, String status) {
        if (!java.util.Set.of("SELLING", "TAKEN_DOWN", "SOLD").contains(status))
            throw new IllegalArgumentException("商品状态无效");
        product.setStatus(status);
        productMapper.updateById(product);
    }
}

