package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.MetricService;
import com.example.youwu.service.UserService;
import com.example.youwu.vo.MetricDefVO;
import com.example.youwu.vo.MetricPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 指标查询接口。
 *
 * 参数只接受指标 code + 时间范围；SQL 来自 metric_def，不来自用户。
 */
@RestController
@RequestMapping("/api/metrics")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.clickhouse.enabled", havingValue = "true")
public class MetricController {

    private final MetricService metricService;
    private final UserService userService;

    @GetMapping
    public Result<List<MetricDefVO>> list() {
        requireAdmin();
        return Result.success(metricService.listDefinitions());
    }

    @GetMapping("/overview")
    public Result<Map<String, List<MetricPoint>>> overview(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        requireAdmin();
        LocalDate e = end == null ? LocalDate.now() : end;
        LocalDate s = start == null ? e.minusDays(6) : start;
        return Result.success(metricService.overview(s, e));
    }

    @GetMapping("/{code}")
    public Result<List<MetricPoint>> query(
            @PathVariable String code,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        requireAdmin();
        LocalDate e = end == null ? LocalDate.now() : end;
        LocalDate s = start == null ? e.minusDays(6) : start;
        return Result.success(metricService.query(code, s, e));
    }

    private void requireAdmin() {
        userService.requireAdmin(UserContext.require());
    }
}
