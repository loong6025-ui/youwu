package com.example.youwu.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.common.ErrorCode;
import com.example.youwu.data.event.EventEnvelope;
import com.example.youwu.entity.Item;
import com.example.youwu.entity.OutboxEvent;
import com.example.youwu.entity.TradeOrder;
import com.example.youwu.exception.BizException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 交易状态机：每一条合法/非法迁移都要有断言。
 *
 * 订单状态与资金状态分离，测试也要同时断言两者。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TradeOrderStateMachineTest extends TradeOrderTestSupport {

    @Autowired
    private TradeOrderService tradeOrderService;

    private Long sellerId;
    private Long buyerId;
    private Long otherUserId;
    private Long itemId;

    @BeforeEach
    void setUp() {
        sellerId = createUser("seller");
        buyerId = createUser("buyer");
        otherUserId = createUser("other");
        itemId = createItem(sellerId, new BigDecimal("499.00"));
    }

    @Test
    @DisplayName("正向状态机：待付款 → 已付款 → 已发货 → 已签收 → 已完成")
    void 正向状态机() {
        Long orderId = tradeOrderService.createOrder(buyerId, itemId, "happy-path");

        TradeOrder order = tradeOrderMapper.selectById(orderId);
        assertThat(order.getOrderStatus()).isEqualTo(TradeOrder.ORDER_PENDING_PAYMENT);
        assertThat(order.getFundStatus()).isEqualTo(TradeOrder.FUND_NOT_ESCROWED);
        assertThat(itemMapper.selectById(itemId).getStatus()).isEqualTo(Item.STATUS_LOCKED);

        tradeOrderService.pay(orderId, buyerId);
        order = tradeOrderMapper.selectById(orderId);
        assertThat(order.getOrderStatus()).isEqualTo(TradeOrder.ORDER_PAID);
        assertThat(order.getFundStatus()).isEqualTo(TradeOrder.FUND_ESCROWED);
        assertThat(order.getPayTime()).isNotNull();

        tradeOrderService.ship(orderId, sellerId);
        order = tradeOrderMapper.selectById(orderId);
        assertThat(order.getOrderStatus()).isEqualTo(TradeOrder.ORDER_SHIPPED);
        assertThat(order.getShipTime()).isNotNull();

        tradeOrderService.receive(orderId, buyerId);
        order = tradeOrderMapper.selectById(orderId);
        assertThat(order.getOrderStatus()).isEqualTo(TradeOrder.ORDER_RECEIVED);
        assertThat(order.getReceiveTime()).isNotNull();

        tradeOrderService.confirm(orderId, buyerId);
        order = tradeOrderMapper.selectById(orderId);
        assertThat(order.getOrderStatus()).isEqualTo(TradeOrder.ORDER_COMPLETED);
        assertThat(order.getFundStatus()).isEqualTo(TradeOrder.FUND_RELEASED);
        assertThat(order.getFinishTime()).isNotNull();
        assertThat(itemMapper.selectById(itemId).getStatus()).isEqualTo(Item.STATUS_SOLD);
    }

    @Test
    @DisplayName("重复支付被拒，状态和资金状态都不被二次改写")
    void 重复支付幂等() {
        Long orderId = tradeOrderService.createOrder(buyerId, itemId, "pay-twice");
        tradeOrderService.pay(orderId, buyerId);

        assertBizCode(() -> tradeOrderService.pay(orderId, buyerId), ErrorCode.CONFLICT);

        TradeOrder order = tradeOrderMapper.selectById(orderId);
        assertThat(order.getOrderStatus()).isEqualTo(TradeOrder.ORDER_PAID);
        assertThat(order.getFundStatus()).isEqualTo(TradeOrder.FUND_ESCROWED);
    }

    @Test
    @DisplayName("未付款不能发货")
    void 未付款不能发货() {
        Long orderId = tradeOrderService.createOrder(buyerId, itemId, "ship-before-pay");
        assertBizCode(() -> tradeOrderService.ship(orderId, sellerId), ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("买家不能发货，卖家不能支付")
    void 角色不能越界() {
        Long orderId = tradeOrderService.createOrder(buyerId, itemId, "role-check");

        assertBizCode(() -> tradeOrderService.ship(orderId, buyerId), ErrorCode.FORBIDDEN);
        assertBizCode(() -> tradeOrderService.pay(orderId, sellerId), ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("取消待付款订单，商品从锁定恢复为在售")
    void 取消订单释放商品() {
        Long orderId = tradeOrderService.createOrder(buyerId, itemId, "cancel");

        tradeOrderService.cancel(orderId, buyerId);

        assertThat(tradeOrderMapper.selectById(orderId).getOrderStatus())
                .isEqualTo(TradeOrder.ORDER_CANCELLED);
        assertThat(itemMapper.selectById(itemId).getStatus()).isEqualTo(Item.STATUS_ON_SALE);

        assertBizCode(() -> tradeOrderService.cancel(orderId, buyerId), ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("不能购买自己的商品")
    void 不能购买自己的商品() {
        assertBizCode(() -> tradeOrderService.createOrder(sellerId, itemId, "self-buy"),
                ErrorCode.BAD_REQUEST);
    }

    @Test
    @DisplayName("同一幂等键重复创建返回同一订单，只落一条记录")
    void 幂等创建() {
        Long first = tradeOrderService.createOrder(buyerId, itemId, "same-key");
        Long second = tradeOrderService.createOrder(buyerId, itemId, "same-key");

        assertThat(second).isEqualTo(first);
        assertThat(tradeOrderMapper.selectCount(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getBuyerId, buyerId))).isEqualTo(1);
    }

    @Test
    @DisplayName("买家和卖家分别能看到自己的订单，非参与者看不到")
    void 订单可见性() {
        Long orderId = tradeOrderService.createOrder(buyerId, itemId, "visibility");

        assertThat(tradeOrderService.getOrderDetail(orderId, buyerId).id()).isEqualTo(orderId);
        assertThat(tradeOrderService.getOrderDetail(orderId, sellerId).id()).isEqualTo(orderId);
        assertBizCode(() -> tradeOrderService.getOrderDetail(orderId, otherUserId),
                ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("下单与支付分别写入 Outbox，金额与订单一致")
    void 交易事件写入Outbox() {
        Long orderId = tradeOrderService.createOrder(buyerId, itemId, "outbox-events");
        tradeOrderService.pay(orderId, buyerId);

        var events = outboxMapper.selectList(new LambdaQueryWrapper<OutboxEvent>()
                .eq(OutboxEvent::getPartitionKey, String.valueOf(buyerId))
                .orderByAsc(OutboxEvent::getId));

        assertThat(events).extracting(OutboxEvent::getEventType)
                .containsSubsequence("order_created", "order_paid");
        assertThat(events).allSatisfy(event ->
                assertThat(EventEnvelope.fromJson(event.getPayload()).amount())
                        .isEqualByComparingTo("499.00"));
    }

    @Test
    @DisplayName("订单列表按 buyer/seller 角色过滤")
    void 订单列表按角色过滤() {
        tradeOrderService.createOrder(buyerId, itemId, "list-role");

        assertThat(tradeOrderService.listMyOrders(buyerId, "buyer")).hasSize(1);
        assertThat(tradeOrderService.listMyOrders(sellerId, "seller")).hasSize(1);
        assertThat(tradeOrderService.listMyOrders(otherUserId, "buyer")).isEmpty();
        assertBizCode(() -> tradeOrderService.listMyOrders(buyerId, "admin"),
                ErrorCode.BAD_REQUEST);
    }

    private void assertBizCode(ThrowingCallable callable, ErrorCode expected) {
        assertThatThrownBy(callable)
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getErrorCode()).isEqualTo(expected));
    }
}
