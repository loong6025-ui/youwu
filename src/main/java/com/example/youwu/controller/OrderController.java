package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.entity.Orders;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * 订单接口。
 *
 * 相对原实现的改动：
 *   1. 不再手工解析 @RequestHeader("token") —— 身份来自 UserContext
 *   2. 去掉逐方法 try/catch —— 交给 GlobalExceptionHandler 统一转错误码
 *   3. Controller 保持"接参 → 调 Service → 包 Result"三件事，不写业务判断
 *
 * ⚠️ 订单模型是临时的，M3 会整体替换，见 OrderServiceImpl 的说明。
 */
@RestController
@RequestMapping("/api/order")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping("/create")
    public Result<Long> createOrder(@RequestParam String productName,
                                    @RequestParam BigDecimal amount) {
        return Result.success(orderService.createOrder(UserContext.require(), productName, amount));
    }

    @GetMapping("/list")
    public Result<List<Orders>> getMyOrders() {
        return Result.success(orderService.getMyOrders(UserContext.require()));
    }

    @GetMapping("/detail/{orderId}")
    public Result<Orders> getOrderDetail(@PathVariable Long orderId) {
        return Result.success(orderService.getOrderDetail(orderId, UserContext.require()));
    }

    @PostMapping("/pay")
    public Result<Void> payOrder(@RequestParam Long orderId) {
        orderService.payOrder(orderId, UserContext.require());
        return Result.success();
    }
}
