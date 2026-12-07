package com.example.youwu.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建订单入参。
 *
 * 幂等键优先从请求头 Idempotency-Key 读取；
 * 放在 body 里是为了方便命令行/测试直接调用。
 * 客户端重试必须复用同一个键，否则会被当成新请求。
 */
@Data
public class CreateTradeOrderRequest {

    @NotNull(message = "itemId 不能为空")
    private Long itemId;

    @Size(max = 64, message = "idempotencyKey 长度不能超过 64")
    private String idempotencyKey;
}
