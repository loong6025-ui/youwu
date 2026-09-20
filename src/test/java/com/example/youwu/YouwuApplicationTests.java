package com.example.youwu;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class YouwuApplicationTests {

    @Test
    void 上下文能正常启动() {
        // 这一条同时验证了：MyBatis-Plus boot4 starter 与 Spring AI 能共存，
        // 以及 JwtProperties 的启动期校验没有误伤正常配置。
    }
}
