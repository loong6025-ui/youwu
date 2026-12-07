package com.example.youwu.service;

import com.example.youwu.entity.Item;
import com.example.youwu.entity.User;
import com.example.youwu.mapper.ItemMapper;
import com.example.youwu.mapper.OutboxMapper;
import com.example.youwu.mapper.TradeOrderMapper;
import com.example.youwu.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * 交易测试的公共数据准备。
 *
 * 不使用固定用户名/商品 ID —— 测试库是共享的，
 * 固定值会让并发测试和重复执行互相污染。
 */
abstract class TradeOrderTestSupport {

    @Autowired
    protected UserMapper userMapper;

    @Autowired
    protected ItemMapper itemMapper;

    @Autowired
    protected TradeOrderMapper tradeOrderMapper;

    @Autowired
    protected OutboxMapper outboxMapper;

    protected Long createUser(String prefix) {
        User user = new User();
        user.setUsername(prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        // 测试占位哈希，不参与任何密码校验
        user.setPassword("$2a$10$placeholder-hash-not-used-in-tests");
        user.setNickname(prefix);
        user.setCreditScore(100);
        user.setStatus(0);
        userMapper.insert(user);
        return user.getId();
    }

    protected Long createItem(Long sellerId, BigDecimal price) {
        Item item = new Item();
        item.setSellerId(sellerId);
        item.setTitle("测试商品");
        item.setDescription("交易状态机测试");
        item.setImages(List.of());
        item.setCategory("test");
        item.setPrice(price);
        item.setOriginalPrice(price);
        item.setConditionLv(9);
        item.setNegotiable(1);
        item.setMinPrice(price);
        item.setDelivery(2);
        item.setStatus(Item.STATUS_ON_SALE);
        item.setVersion(0);
        itemMapper.insert(item);
        return item.getId();
    }
}
