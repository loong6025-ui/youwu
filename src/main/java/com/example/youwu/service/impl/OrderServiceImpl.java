package com.example.youwu.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.youwu.entity.Orders;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.OrderMapper;
import com.example.youwu.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 订单服务。
 *
 * ⚠️ 现状说明：这套订单模型是【临时】的。
 *    它只有 productName + amount，没有买家/卖家/商品实体，无法支撑
 *    "人人都是卖家"的二手交易。M3（交易闭环）会用 trade_order 表整体替换，
 *    届时订单状态机与资金状态机会拆成两个独立字段。
 *    当前保留它，只是为了让现有功能在 M0 阶段继续可用。
 *
 * 本轮改动聚焦两点：
 *   1. 越权：查询条件带 user_id 进 SQL，不再"先查出来再在 Java 里比对"
 *   2. 幂等：支付改为条件更新（CAS），靠影响行数判断，不再"先查后改"
 */
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private static final int STATUS_PENDING = 0;
    private static final int STATUS_PAID = 1;

    private static final DateTimeFormatter ORDER_NO_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderMapper orderMapper;

    @Override
    public Long createOrder(Long userId, String productName, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw BizException.badRequest("金额必须大于 0");
        }

        Orders order = new Orders();
        order.setUserId(userId);
        order.setOrderNo(generateOrderNo());
        order.setProductName(productName);
        order.setAmount(amount);
        order.setStatus(STATUS_PENDING);

        orderMapper.insert(order);
        return order.getId();
    }

    @Override
    public List<Orders> getMyOrders(Long userId) {
        LambdaQueryWrapper<Orders> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Orders::getUserId, userId)
                .orderByDesc(Orders::getCreateTime);
        return orderMapper.selectList(wrapper);
    }

    @Override
    public Orders getOrderDetail(Long orderId, Long userId) {
        // ★ user_id 进 WHERE 条件，而不是查出来再比对。
        //   原写法（selectById 后比较 getUserId）在新增查询路径时极易漏掉比对；
        //   写进 SQL 后，越权的查询天然返回空，不存在"忘记判断"的可能。
        LambdaQueryWrapper<Orders> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Orders::getId, orderId)
                .eq(Orders::getUserId, userId);

        Orders order = orderMapper.selectOne(wrapper);
        if (order == null) {
            // ★ 他人的订单与不存在的订单返回同一提示，
            //   否则这个接口就成了"订单 ID 是否存在"的探测器。
            throw BizException.notFound("订单不存在");
        }
        return order;
    }

    @Override
    public void payOrder(Long orderId, Long userId) {
        // ★ 条件更新（CAS）：只有【属于该用户】且【状态为待支付】时才能更新成功。
        //   原子性由数据库保证，并发重复支付时只有一个请求能把 status 从 0 改成 1，
        //   另一个的影响行数为 0 —— 天然幂等，不需要额外加锁。
        //   原写法"先 selectById 判断 status 再 updateById"在并发下会双重扣款。
        LambdaUpdateWrapper<Orders> update = new LambdaUpdateWrapper<>();
        update.eq(Orders::getId, orderId)
                .eq(Orders::getUserId, userId)
                .eq(Orders::getStatus, STATUS_PENDING)
                .set(Orders::getStatus, STATUS_PAID)
                .set(Orders::getPayTime, LocalDateTime.now());

        int affected = orderMapper.update(null, update);
        if (affected == 0) {
            // 更新失败要区分原因，给出准确提示。
            // 这里重新查一次是值得的：它只发生在失败路径上。
            Orders existing = orderMapper.selectById(orderId);
            if (existing == null || !existing.getUserId().equals(userId)) {
                throw BizException.notFound("订单不存在");
            }
            throw BizException.conflict("订单当前状态不可支付（可能已支付或已完成）");
        }
    }

    /**
     * 订单号：时间戳 + 6 位随机数。
     * 唯一性由数据库唯一索引兜底，这里只求低碰撞概率与可读性。
     * M3 会换成雪花算法。
     */
    private String generateOrderNo() {
        return LocalDateTime.now().format(ORDER_NO_FORMAT)
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }
}
