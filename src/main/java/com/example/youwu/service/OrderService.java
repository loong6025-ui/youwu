package com.example.youwu.service;

import com.example.youwu.entity.Orders;
import java.util.List;
import java.math.BigDecimal;

public interface OrderService {
    Long createOrder(Long userId, String productName, BigDecimal amount);
    List<Orders> getMyOrders(Long userId);
    Orders getOrderDetail(Long orderId, Long userId);
    void payOrder(Long orderId, Long userId);
}