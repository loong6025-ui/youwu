package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.FollowService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class FollowController {

    private final FollowService followService;

    /** 切换关注状态，返回切换后是否已关注 */
    @PostMapping("/{userId}/follow")
    public Result<Boolean> toggle(@PathVariable Long userId) {
        return Result.success(followService.toggle(UserContext.require(), userId));
    }
}
