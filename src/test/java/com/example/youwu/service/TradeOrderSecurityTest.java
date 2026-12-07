package com.example.youwu.service;

import com.example.youwu.common.ErrorCode;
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
 * 订单越权验证。
 *
 * 关键约定：
 *   - 非买卖双方 → 404（不暴露订单是否存在）
 *   - 是参与方但角色不对 → 403（买家不能发货，卖家不能支付）
 *   - 角色对但状态不对 → 409
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TradeOrderSecurityTest extends TradeOrderTestSupport {

    @Autowired
    private TradeOrderService tradeOrderService;

    private Long sellerId;
    private Long buyerId;
    private Long otherUserId;
    private Long itemId;
    private Long orderId;

    @BeforeEach
    void setUp() {
        sellerId = createUser("seller");
        buyerId = createUser("buyer");
        otherUserId = createUser("other");
        itemId = createItem(sellerId, new BigDecimal("299.00"));
        orderId = tradeOrderService.createOrder(buyerId, itemId, "security-order");
    }

    @Test
    @DisplayName("买家和卖家本人可以查看订单，其他人返回 404")
    void 订单详情可见性() {
        assertThat(tradeOrderService.getOrderDetail(orderId, buyerId).id()).isEqualTo(orderId);
        assertThat(tradeOrderService.getOrderDetail(orderId, sellerId).id()).isEqualTo(orderId);

        assertBizCode(() -> tradeOrderService.getOrderDetail(orderId, otherUserId),
                ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("非买家不能支付，且返回 404 而不是 403")
    void 他人不能支付() {
        assertBizCode(() -> tradeOrderService.pay(orderId, otherUserId), ErrorCode.NOT_FOUND);
        assertBizCode(() -> tradeOrderService.pay(orderId, sellerId), ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("买家不能发货，卖家不能支付")
    void 角色边界() {
        assertBizCode(() -> tradeOrderService.ship(orderId, buyerId), ErrorCode.FORBIDDEN);
        assertBizCode(() -> tradeOrderService.pay(orderId, sellerId), ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("订单列表只返回当前用户作为买家或卖家的订单")
    void 列表不泄露他人订单() {
        assertThat(tradeOrderService.listMyOrders(buyerId, "buyer")).hasSize(1);
        assertThat(tradeOrderService.listMyOrders(sellerId, "seller")).hasSize(1);
        assertThat(tradeOrderService.listMyOrders(otherUserId, "buyer")).isEmpty();
        assertThat(tradeOrderService.listMyOrders(otherUserId, "seller")).isEmpty();
    }

    private void assertBizCode(ThrowingCallable callable, ErrorCode expected) {
        assertThatThrownBy(callable)
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getErrorCode()).isEqualTo(expected));
    }
}
