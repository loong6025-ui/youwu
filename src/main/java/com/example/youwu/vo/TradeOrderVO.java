package com.example.youwu.vo;

import com.example.youwu.entity.TradeOrder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单出参。
 *
 * entity 绝不直接返回给前端 —— 这里只暴露订单字段，
 * 后续如果 Order 增加内部备注/风控标记，也不会意外泄露。
 *
 * itemTitle / postId 等展示字段由 Service 批量补齐，不改变订单表结构。
 * 订单页需要让用户知道"买的是哪件东西"，但订单本身不应该冗余商品标题。
 */
public record TradeOrderVO(
        Long id,
        String orderNo,
        Long itemId,
        Long buyerId,
        Long sellerId,
        BigDecimal amount,
        Integer orderStatus,
        Integer fundStatus,
        LocalDateTime createTime,
        LocalDateTime payTime,
        LocalDateTime shipTime,
        LocalDateTime receiveTime,
        LocalDateTime finishTime,
        Long postId,
        String itemTitle,
        String itemCover,
        String buyerNickname,
        String sellerNickname
) {

    public static TradeOrderVO from(TradeOrder order) {
        return from(order, null, null, null, null, null);
    }

    public static TradeOrderVO from(TradeOrder order,
                                    Long postId,
                                    String itemTitle,
                                    String itemCover,
                                    String buyerNickname,
                                    String sellerNickname) {
        return new TradeOrderVO(
                order.getId(),
                order.getOrderNo(),
                order.getItemId(),
                order.getBuyerId(),
                order.getSellerId(),
                order.getAmount(),
                order.getOrderStatus(),
                order.getFundStatus(),
                order.getCreateTime(),
                order.getPayTime(),
                order.getShipTime(),
                order.getReceiveTime(),
                order.getFinishTime(),
                postId,
                itemTitle,
                itemCover,
                buyerNickname,
                sellerNickname
        );
    }
}
