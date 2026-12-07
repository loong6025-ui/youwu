package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.dto.TrackBatchRequest;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.TrackService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 埋点入口。公开访问：未登录也能上报匿名事件；
 * 有合法 token 时 JwtInterceptor 会写入 UserContext，事件自动带上 userId。
 */
@RestController
@RequestMapping("/api/track")
@RequiredArgsConstructor
public class TrackController {

    private final TrackService trackService;

    @PostMapping
    public Result<Integer> track(@Valid @RequestBody TrackBatchRequest request) {
        return Result.success(trackService.track(UserContext.get(), request.getEvents()));
    }
}
