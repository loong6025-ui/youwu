package com.example.youwu.service;

import com.example.youwu.common.ErrorCode;
import com.example.youwu.entity.Orders;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.OrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
 * 订单的越权与幂等验证。
 *
 * 这两条是交易类系统最容易出、后果最直接的问题：
 *   - 越权：能看到/操作别人的订单
 *   - 幂等：重复支付导致状态错乱
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OrderSecurityTest {

    private static final Long USER_A = 900001L;
    private static final Long USER_B = 900002L;

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderMapper orderMapper;

    @BeforeEach
    void setUp() {
        orderMapper.delete(new LambdaQueryWrapper<Orders>()
                .in(Orders::getUserId, USER_A, USER_B));
    }

    @Test
    @DisplayName("用户 B 无法查看用户 A 的订单，且返回的是「不存在」而非「无权限」")
    void 横向越权被阻止() {
        Long orderId = orderService.createOrder(USER_A, "胶片机", new BigDecimal("450.00"));

        assertThatThrownBy(() -> orderService.getOrderDetail(orderId, USER_B))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getErrorCode())
                        .isEqualTo(ErrorCode.NOT_FOUND));

        // A 自己能正常看到
        assertThat(orderService.getOrderDetail(orderId, USER_A).getId()).isEqualTo(orderId);
    }

    @Test
    @DisplayName("用户 B 无法支付用户 A 的订单")
    void 他人无法代付() {
        Long orderId = orderService.createOrder(USER_A, "机械键盘", new BigDecimal("299.00"));

        assertThatThrownBy(() -> orderService.payOrder(orderId, USER_B))
                .isInstanceOf(BizException.class);

        // A 的订单状态未被改动
        assertThat(orderService.getOrderDetail(orderId, USER_A).getStatus()).isZero();
    }

    @Test
    @DisplayName("重复支付被拒且状态不错乱（条件更新保证幂等）")
    void 重复支付幂等() {
        Long orderId = orderService.createOrder(USER_A, "显示器", new BigDecimal("899.00"));

        orderService.payOrder(orderId, USER_A);
        assertThat(orderService.getOrderDetail(orderId, USER_A).getStatus()).isEqualTo(1);

        assertThatThrownBy(() -> orderService.payOrder(orderId, USER_A))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getErrorCode())
                        .isEqualTo(ErrorCode.CONFLICT));

        // 状态仍是「已支付」，没有被二次改写
        assertThat(orderService.getOrderDetail(orderId, USER_A).getStatus()).isEqualTo(1);
    }

    @Test
    @DisplayName("订单列表只返回自己的订单")
    void 列表不泄露他人订单() {
        orderService.createOrder(USER_A, "A 的商品", new BigDecimal("100.00"));
        orderService.createOrder(USER_B, "B 的商品", new BigDecimal("200.00"));
        orderService.createOrder(USER_B, "B 的另一件", new BigDecimal("300.00"));

        assertThat(orderService.getMyOrders(USER_A)).hasSize(1);
        assertThat(orderService.getMyOrders(USER_B)).hasSize(2);
    }

    @Test
    @DisplayName("金额非正数被拒")
    void 非法金额被拒() {
        assertThatThrownBy(() -> orderService.createOrder(USER_A, "白送", BigDecimal.ZERO))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> orderService.createOrder(USER_A, "倒贴", new BigDecimal("-1.00")))
                .isInstanceOf(BizException.class);
    }
}
