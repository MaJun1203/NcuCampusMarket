package com.campustrade.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campustrade.common.Result;
import com.campustrade.entity.ChatMessage;
import com.campustrade.entity.Conversation;
import com.campustrade.entity.Product;
import com.campustrade.entity.User;
import com.campustrade.mapper.ChatMessageMapper;
import com.campustrade.mapper.ConversationMapper;
import com.campustrade.mapper.ProductMapper;
import com.campustrade.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    @Autowired private com.campustrade.mapper.TransactionMapper transactionMapper;
    @Autowired private ConversationMapper conversationMapper;
    @Autowired private ChatMessageMapper chatMessageMapper;
    @Autowired private UserMapper userMapper;
    @Autowired private ProductMapper productMapper;

    @PostMapping("/conversation")
    public Result<Map<String,Object>> getOrCreate(Authentication auth, @RequestBody Map<String,Long> body) {
        Long userId = getUserId(auth);
        if (userId == null) return Result.error(401, "请先登录");

        Long sellerId = body.get("sellerId");
        Long productId = body.get("productId");
        Long buyerId = userId;
        if (body.get("transactionId") != null) {
            var order = transactionMapper.selectById(body.get("transactionId"));
            if (order == null || !(userId.equals(order.getBuyerId()) || userId.equals(order.getSellerId())))
                return Result.error(403, "无权联系该预约的交易方");
            buyerId = order.getBuyerId();
            sellerId = order.getSellerId();
            productId = order.getProductId();
        }
        if (sellerId == null || productId == null) {
            return Result.error(400, "缺少卖家或商品信息");
        }
        if (sellerId.equals(buyerId)) {
            return Result.error(400, "不能与自己发起对话");
        }

        Product product = productMapper.selectById(productId);
        if (product == null) return Result.error(404, "商品不存在");
        if (!sellerId.equals(product.getUserId())) {
            return Result.error(400, "卖家与商品信息不匹配");
        }

        Conversation exist = conversationMapper.selectOne(new LambdaQueryWrapper<Conversation>()
            .eq(Conversation::getBuyerId, buyerId).eq(Conversation::getSellerId, sellerId)
            .eq(Conversation::getProductId, productId));
        if (exist == null) {
            exist = conversationMapper.selectOne(new LambdaQueryWrapper<Conversation>()
                .eq(Conversation::getBuyerId, sellerId).eq(Conversation::getSellerId, buyerId)
                .eq(Conversation::getProductId, productId));
        }
        if (exist == null) {
            exist = new Conversation();
            exist.setBuyerId(buyerId);
            exist.setSellerId(sellerId);
            exist.setProductId(productId);
            exist.setBuyerUnread(0);
            exist.setSellerUnread(0);
            exist.setCreateTime(LocalDateTime.now());
            conversationMapper.insert(exist);
        }

        Map<String,Object> data = new HashMap<>();
        data.put("conversationId", exist.getId());
        data.put("sellerId", exist.getSellerId());
        data.put("buyerId", exist.getBuyerId());
        return Result.success(data);
    }

    @PostMapping("/send")
    public Result<?> send(Authentication auth, @RequestParam Long conversationId, @RequestParam String content) {
        Long userId = getUserId(auth);
        if (userId == null) return Result.error(401, "请先登录");

        Conversation conv = conversationMapper.selectById(conversationId);
        if (conv == null) return Result.error(404, "对话不存在");
        if (!isParticipant(conv, userId)) return Result.error(403, "无权访问此对话");

        String message = content == null ? "" : content.trim();
        if (message.isEmpty()) return Result.error(400, "消息不能为空");
        if (message.length() > 1000) return Result.error(400, "消息不能超过 1000 字");

        ChatMessage msg = new ChatMessage();
        msg.setConversationId(conversationId);
        msg.setSenderId(userId);
        msg.setContent(message);
        msg.setCreateTime(LocalDateTime.now());
        chatMessageMapper.insert(msg);

        conv.setLastMessage(message);
        conv.setLastTime(LocalDateTime.now());
        if (userId.equals(conv.getBuyerId())) {
            conv.setSellerUnread(conv.getSellerUnread() == null ? 1 : conv.getSellerUnread() + 1);
        } else {
            conv.setBuyerUnread(conv.getBuyerUnread() == null ? 1 : conv.getBuyerUnread() + 1);
        }
        conversationMapper.updateById(conv);
        return Result.success();
    }

    @GetMapping("/conversations")
    public Result<List<Map<String,Object>>> conversations(Authentication auth) {
        Long userId = getUserId(auth);
        if (userId == null) return Result.error(401, "请先登录");
        List<Conversation> list = conversationMapper.selectList(new LambdaQueryWrapper<Conversation>()
            .and(w -> w.eq(Conversation::getBuyerId, userId).or().eq(Conversation::getSellerId, userId))
            .orderByDesc(Conversation::getLastTime));

        List<Map<String,Object>> result = new ArrayList<>();
        for (Conversation c : list) {
            Map<String,Object> item = new HashMap<>();
            item.put("id", c.getId());
            item.put("productId", c.getProductId());
            item.put("lastMessage", c.getLastMessage());
            item.put("lastTime", c.getLastTime());

            Long otherId = c.getBuyerId().equals(userId) ? c.getSellerId() : c.getBuyerId();
            User other = userMapper.selectById(otherId);
            item.put("otherUserId", otherId);
            item.put("otherNickname", other != null ? (other.getNickname() != null ? other.getNickname() : "校友" + other.getId()) : "未知用户");

            int unread = c.getBuyerId().equals(userId) ? (c.getBuyerUnread() != null ? c.getBuyerUnread() : 0)
                                                        : (c.getSellerUnread() != null ? c.getSellerUnread() : 0);
            item.put("unread", unread);
            result.add(item);
        }
        return Result.success(result);
    }

    @GetMapping("/messages/{conversationId}")
    public Result<IPage<ChatMessage>> messages(Authentication auth, @PathVariable Long conversationId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int pageSize) {
        Long userId = getUserId(auth);
        if (userId == null) return Result.error(401, "请先登录");

        Conversation conv = conversationMapper.selectById(conversationId);
        if (conv == null) return Result.error(404, "对话不存在");
        if (!isParticipant(conv, userId)) return Result.error(403, "无权访问此对话");

        int safePageSize = Math.min(Math.max(pageSize, 1), 100);
        Page<ChatMessage> p = new Page<>(Math.max(page, 1), safePageSize);
        return Result.success(chatMessageMapper.selectPage(p,
            new LambdaQueryWrapper<ChatMessage>().eq(ChatMessage::getConversationId, conversationId)
                .orderByAsc(ChatMessage::getCreateTime)));
    }

    @PutMapping("/read/{conversationId}")
    public Result<?> markRead(Authentication auth, @PathVariable Long conversationId) {
        Long userId = getUserId(auth);
        if (userId == null) return Result.error(401, "请先登录");

        Conversation conv = conversationMapper.selectById(conversationId);
        if (conv == null) return Result.error(404, "对话不存在");
        if (!isParticipant(conv, userId)) return Result.error(403, "无权访问此对话");

        if (userId.equals(conv.getBuyerId())) {
            conv.setBuyerUnread(0);
        } else {
            conv.setSellerUnread(0);
        }
        conversationMapper.updateById(conv);
        return Result.success();
    }

    @GetMapping("/unread")
    public Result<Map<String,Integer>> unread(Authentication auth) {
        Long userId = getUserId(auth);
        if (userId == null) return Result.error(401, "请先登录");
        List<Conversation> list = conversationMapper.selectList(
            new LambdaQueryWrapper<Conversation>()
                .and(w -> w.eq(Conversation::getBuyerId, userId).or().eq(Conversation::getSellerId, userId)));

        int total = 0;
        for (Conversation c : list) {
            if (userId.equals(c.getBuyerId())) {
                total += (c.getBuyerUnread() != null ? c.getBuyerUnread() : 0);
            } else {
                total += (c.getSellerUnread() != null ? c.getSellerUnread() : 0);
            }
        }
        Map<String,Integer> data = new HashMap<>();
        data.put("total", total);
        data.put("reservations",transactionMapper.reminders(userId));
        return Result.success(data);
    }

    private boolean isParticipant(Conversation conversation, Long userId) {
        return userId.equals(conversation.getBuyerId()) || userId.equals(conversation.getSellerId());
    }

    private Long getUserId(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) return null;
        return (Long) auth.getPrincipal();
    }
}
