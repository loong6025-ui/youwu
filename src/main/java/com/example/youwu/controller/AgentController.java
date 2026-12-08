package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.dto.AgentChatRequest;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.DataAgentService;
import com.example.youwu.service.UserService;
import com.example.youwu.vo.AgentChatResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 数据 Agent 接口。需要登录；Agent 内部只做只读指标查询。
 */
@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.clickhouse.enabled", havingValue = "true")
public class AgentController {

    private final DataAgentService dataAgentService;
    private final UserService userService;

    @PostMapping("/chat")
    public Result<AgentChatResponse> chat(@Valid @RequestBody AgentChatRequest request) {
        Long userId = UserContext.require();
        userService.requireAdmin(userId);
        return Result.success(dataAgentService.chat(userId, request.getQuestion()));
    }

    @GetMapping("/weekly-report")
    public Result<String> weeklyReport(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        userService.requireAdmin(UserContext.require());
        LocalDate e = end == null ? LocalDate.now() : end;
        LocalDate s = start == null ? e.minusDays(6) : start;
        return Result.success(dataAgentService.weeklyReport(s, e));
    }
}
