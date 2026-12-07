package com.example.youwu.service;

import com.example.youwu.vo.TradeOrderVO;

import java.util.List;

public interface TradeOrderService {

    /** 创建订单并锁定商品；同一 (buyerId, idempotencyKey) 重复调用返回同一订单 */
    Long createOrder(Long buyerId, Long itemId, String idempotencyKey);

    /** role=buyer|seller；只返回当前用户作为买家或卖家的订单 */
    List<TradeOrderVO> listMyOrders(Long userId, String role);

    /** 买家或卖家本人才能查看 */
    TradeOrderVO getOrderDetail(Long orderId, Long userId);

    void pay(Long orderId, Long buyerId);

    void ship(Long orderId, Long sellerId);

    void receive(Long orderId, Long buyerId);

    /** 买家确认收货：订单完成 + 资金放款 + 商品置为已售出 */
    void confirm(Long orderId, Long buyerId);

    /** 待付款订单取消：商品从锁定恢复为在售 */
    void cancel(Long orderId, Long buyerId);
}
