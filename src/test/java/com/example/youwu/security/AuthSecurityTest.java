package com.example.youwu.security;

import com.example.youwu.entity.User;
import com.example.youwu.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 鉴权行为验证。
 *
 * 这些是 M0 的核心验收项 —— 它们证明"鉴权从每个 Controller 的手工解析
 * 收敛到了统一拦截器"，且失败方向是安全的（默认拒绝）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthSecurityTest {

    private static final String TEST_USERNAME = "m0_auth_test";
    private static final String TEST_PASSWORD = "test-password-123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserMapper userMapper;

    @BeforeEach
    void setUp() {
        userMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                .eq(User::getUsername, TEST_USERNAME));
    }

    @Test
    @DisplayName("注册 → 登录 → 带 token 访问受保护接口，全链路走通")
    void 完整认证链路() throws Exception {
        mockMvc.perform(post("/api/user/register")
                        .contentType("application/json")
                        .content("""
                                {"username":"%s","password":"%s"}""".formatted(TEST_USERNAME, TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isNumber());

        String loginBody = mockMvc.perform(post("/api/user/login")
                        .contentType("application/json")
                        .content("""
                                {"username":"%s","password":"%s"}""".formatted(TEST_USERNAME, TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString();

        String token = extractToken(loginBody);
        assertThat(token).isNotBlank();

        mockMvc.perform(get("/api/user/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value(TEST_USERNAME))
                // ★ 关键断言：响应里绝不能出现 password 字段
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    @DisplayName("不带 token 访问受保护接口 → 401，而不是放行")
    void 无token被拒() throws Exception {
        mockMvc.perform(get("/api/user/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("伪造 / 格式错误的 token → 401")
    void 非法token被拒() throws Exception {
        mockMvc.perform(get("/api/user/me").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(jsonPath("$.code").value(401));

        // 缺少 Bearer 前缀
        mockMvc.perform(get("/api/user/me").header("Authorization", "some-token"))
                .andExpect(jsonPath("$.code").value(401));

        // 空字符串
        mockMvc.perform(get("/api/user/me").header("Authorization", "Bearer "))
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("注册重复用户名 → 409 冲突，而不是 500")
    void 重复用户名返回冲突码() throws Exception {
        String body = """
                {"username":"%s","password":"%s"}""".formatted(TEST_USERNAME, TEST_PASSWORD);

        mockMvc.perform(post("/api/user/register").contentType("application/json").content(body))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/api/user/register").contentType("application/json").content(body))
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    @DisplayName("参数校验失败 → 400，并带上可读的提示")
    void 参数校验生效() throws Exception {
        // 密码不足 8 位
        mockMvc.perform(post("/api/user/register")
                        .contentType("application/json")
                        .content("""
                                {"username":"abc","password":"123"}"""))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("登录失败时，用户不存在与密码错误返回同一提示（防用户名枚举）")
    void 登录失败不泄露用户是否存在() throws Exception {
        mockMvc.perform(post("/api/user/register")
                .contentType("application/json")
                .content("""
                        {"username":"%s","password":"%s"}""".formatted(TEST_USERNAME, TEST_PASSWORD)));

        String 密码错误 = mockMvc.perform(post("/api/user/login")
                        .contentType("application/json")
                        .content("""
                                {"username":"%s","password":"wrong-password-999"}""".formatted(TEST_USERNAME)))
                .andReturn().getResponse().getContentAsString();

        String 用户不存在 = mockMvc.perform(post("/api/user/login")
                        .contentType("application/json")
                        .content("""
                                {"username":"no_such_user_xyz","password":"wrong-password-999"}"""))
                .andReturn().getResponse().getContentAsString();

        // 两者的 code 与 message 必须完全一致，否则接口就成了用户名探测器
        assertThat(错误响应特征(密码错误)).isEqualTo(错误响应特征(用户不存在));
    }

    @Test
    @DisplayName("请求结束后 UserContext 被清理，线程复用不会串号")
    void 请求结束后上下文被清理() throws Exception {
        mockMvc.perform(post("/api/user/register")
                .contentType("application/json")
                .content("""
                        {"username":"%s","password":"%s"}""".formatted(TEST_USERNAME, TEST_PASSWORD)));

        String loginBody = mockMvc.perform(post("/api/user/login")
                        .contentType("application/json")
                        .content("""
                                {"username":"%s","password":"%s"}""".formatted(TEST_USERNAME, TEST_PASSWORD)))
                .andReturn().getResponse().getContentAsString();
        String token = extractToken(loginBody);

        mockMvc.perform(get("/api/user/me").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.code").value(200));

        // Tomcat 复用线程：请求结束后必须清空，否则下一个请求会读到上一个用户的 userId
        assertThat(UserContext.get()).isNull();
    }

    private String 错误响应特征(String body) {
        return body.replaceAll("\"data\"\\s*:\\s*null", "");
    }

    private String extractToken(String loginResponseBody) {
        // 响应形如 {"code":200,"message":"success","data":"eyJ..."}
        int key = loginResponseBody.indexOf("\"data\"");
        int start = loginResponseBody.indexOf('"', loginResponseBody.indexOf(':', key)) + 1;
        int end = loginResponseBody.indexOf('"', start);
        return loginResponseBody.substring(start, end);
    }
}
