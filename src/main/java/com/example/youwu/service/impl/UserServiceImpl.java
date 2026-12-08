package com.example.youwu.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.youwu.common.ErrorCode;
import com.example.youwu.dto.LoginRequest;
import com.example.youwu.dto.RegisterRequest;
import com.example.youwu.entity.User;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.UserMapper;
import com.example.youwu.service.UserService;
import com.example.youwu.utils.JwtUtil;
import com.example.youwu.utils.PasswordUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;
    private final JwtUtil jwtUtil;

    @Override
    public Long register(RegisterRequest request) {
        // 前置查重是为了给出友好提示。但真正保证唯一性的是数据库的唯一索引 ——
        // 并发下两个请求可能同时通过这个检查，靠捕获 DuplicateKeyException 兜底。
        if (findByUsername(request.getUsername()) != null) {
            throw BizException.conflict("用户名已被占用");
        }

        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(PasswordUtil.encode(request.getPassword()));
        user.setNickname(request.getNickname() == null || request.getNickname().isBlank()
                ? request.getUsername()
                : request.getNickname());
        user.setCreditScore(100);
        user.setStatus(0);
        user.setRole("USER");

        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw BizException.conflict("用户名已被占用");
        }
        return user.getId();
    }

    @Override
    public String login(LoginRequest request) {
        User user = findByUsername(request.getUsername());

        // ★ 用户不存在与密码错误返回同一个提示。
        //   分开提示等于免费送给攻击者一个用户名枚举接口。
        if (user == null || !PasswordUtil.matches(request.getPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }

        if (user.getStatus() != null && user.getStatus() == 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被封禁");
        }

        return jwtUtil.generateToken(user.getId());
    }

    @Override
    public User findByUsername(String username) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getUsername, username);
        return userMapper.selectOne(wrapper);
    }

    @Override
    public User getById(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw BizException.notFound("用户不存在");
        }
        return user;
    }

    @Override
    public void requireAdmin(Long userId) {
        User user = getById(userId);
        if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
            throw BizException.forbidden("仅数据管理员可访问");
        }
    }
}
