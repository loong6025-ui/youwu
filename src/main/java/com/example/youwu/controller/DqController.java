package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.DataQualityService;
import com.example.youwu.service.UserService;
import com.example.youwu.vo.DqResultVO;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/dq")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.clickhouse.enabled", havingValue = "true")
public class DqController {

    private final DataQualityService dataQualityService;
    private final UserService userService;

    @PostMapping("/run")
    public Result<List<DqResultVO>> run(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        requireAdmin();
        return Result.success(dataQualityService.run(date == null ? LocalDate.now() : date));
    }

    @GetMapping("/results")
    public Result<List<DqResultVO>> latest() {
        requireAdmin();
        return Result.success(dataQualityService.latest());
    }

    private void requireAdmin() {
        userService.requireAdmin(UserContext.require());
    }
}
