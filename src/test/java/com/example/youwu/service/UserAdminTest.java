package com.example.youwu.service;

import com.example.youwu.common.ErrorCode;
import com.example.youwu.entity.User;
import com.example.youwu.exception.BizException;
import com.example.youwu.mapper.UserMapper;
import com.example.youwu.service.impl.UserServiceImpl;
import com.example.youwu.utils.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAdminTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private JwtUtil jwtUtil;

    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(userMapper, jwtUtil);
    }

    @Test
    @DisplayName("ADMIN 可以访问经营数据；USER 返回 403")
    void 管理员校验() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, "ADMIN"));
        when(userMapper.selectById(2L)).thenReturn(user(2L, "USER"));
        when(userMapper.selectById(3L)).thenReturn(user(3L, null));

        assertThatCode(() -> userService.requireAdmin(1L)).doesNotThrowAnyException();

        assertThatThrownBy(() -> userService.requireAdmin(2L))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));

        assertThatThrownBy(() -> userService.requireAdmin(3L))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    }

    private User user(Long id, String role) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        return user;
    }
}
