package com.example.youwu.controller;

import com.example.youwu.common.Result;
import com.example.youwu.dto.LoginRequest;
import com.example.youwu.dto.RegisterRequest;
import com.example.youwu.security.UserContext;
import com.example.youwu.service.UserService;
import com.example.youwu.vo.UserVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 用户接口。
 *
 * 相对原实现的改动：
 *   1. 参数从 @RequestParam 改为 DTO + @Valid，校验规则集中在 DTO 上
 *   2. 去掉逐方法的 try/catch —— 交给 GlobalExceptionHandler
 *   3. 返回值走 UserVO，不再暴露含 password 的实体
 *   4. 不再手工解析 token —— 拦截器已把 userId 放进 UserContext
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping("/register")
    public Result<Long> register(@Valid @RequestBody RegisterRequest request) {
        return Result.success(userService.register(request));
    }

    @PostMapping("/login")
    public Result<String> login(@Valid @RequestBody LoginRequest request) {
        return Result.success(userService.login(request));
    }

    /** 当前登录用户信息 */
    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.success(UserVO.from(userService.getById(UserContext.require())));
    }
}
