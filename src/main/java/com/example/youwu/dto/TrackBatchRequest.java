package com.example.youwu.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量埋点请求。
 *
 * 限制单批 50 条，防止前端一次传几万条把 Kafka/网络打满。
 */
@Data
public class TrackBatchRequest {

    @NotEmpty(message = "events 不能为空")
    @Size(max = 50, message = "单批最多 50 条事件")
    private List<@Valid TrackEventRequest> events;
}
