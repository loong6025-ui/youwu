package com.example.youwu.service;

import com.example.youwu.dto.LoginRequest;
import com.example.youwu.dto.RegisterRequest;
import com.example.youwu.entity.User;

public interface UserService {

    /** 注册，返回新用户 ID */
    Long register(RegisterRequest request);

    /** 登录，返回 JWT token */
    String login(LoginRequest request);

    User findByUsername(String username);

    User getById(Long userId);

    /** 经营数据接口的管理员校验；非 ADMIN 抛 403 */
    void requireAdmin(Long userId);
}
