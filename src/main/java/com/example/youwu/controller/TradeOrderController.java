package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.dto.CreateTradeOrderRequest;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.TradeOrderService;
import com.example.youwu.vo.TradeOrderVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 交易订单接口。
 *
 * Controller 只做三件事：接参、调 Service、包 Result。
 * 身份一律从 UserContext 取，绝不接受前端传 userId。
 *
 * 幂等键优先读 Idempotency-Key 请求头；body 里的同名字段用于命令行/测试。
 */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class TradeOrderController {

    private final TradeOrderService tradeOrderService;

    @PostMapping
    public Result<Long> create(
            @Valid @RequestBody CreateTradeOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        String key = idempotencyKey != null ? idempotencyKey : request.getIdempotencyKey();
        return Result.success(
                tradeOrderService.createOrder(UserContext.require(), request.getItemId(), key));
    }

    @GetMapping
    public Result<List<TradeOrderVO>> list(@RequestParam(defaultValue = "buyer") String role) {
        return Result.success(tradeOrderService.listMyOrders(UserContext.require(), role));
    }

    @GetMapping("/{orderId}")
    public Result<TradeOrderVO> detail(@PathVariable Long orderId) {
        return Result.success(
                tradeOrderService.getOrderDetail(orderId, UserContext.require()));
    }

    @PostMapping("/{orderId}/pay")
    public Result<Void> pay(@PathVariable Long orderId) {
        tradeOrderService.pay(orderId, UserContext.require());
        return Result.success();
    }

    @PostMapping("/{orderId}/ship")
    public Result<Void> ship(@PathVariable Long orderId) {
        tradeOrderService.ship(orderId, UserContext.require());
        return Result.success();
    }

    @PostMapping("/{orderId}/receive")
    public Result<Void> receive(@PathVariable Long orderId) {
        tradeOrderService.receive(orderId, UserContext.require());
        return Result.success();
    }

    @PostMapping("/{orderId}/confirm")
    public Result<Void> confirm(@PathVariable Long orderId) {
        tradeOrderService.confirm(orderId, UserContext.require());
        return Result.success();
    }

    @PostMapping("/{orderId}/cancel")
    public Result<Void> cancel(@PathVariable Long orderId) {
        tradeOrderService.cancel(orderId, UserContext.require());
        return Result.success();
    }
}
