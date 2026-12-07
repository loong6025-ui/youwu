package com.example.youwu.config;

import com.example.youwu.data.ClickHouseClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.util.StringUtils;

/**
 * ClickHouse 连接配置。
 *
 * 默认关闭（app.clickhouse.enabled=false）：
 *   - 没起 ClickHouse 时应用仍能启动，先做业务/交易，不被数据栈阻塞
 *   - 启用时如果密码为空，直接失败，避免静默连到一个空密码实例
 *
 * MySQL 仍然是主数据源，由 Spring Boot 自动配置；这里不注册 DataSource Bean，
 * 只构造一个内部使用 DriverManagerDataSource 的 JdbcTemplate。
 * 代价是每次查询新建连接，演示规模够用；要连接池时再换 HikariCP。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.clickhouse.enabled", havingValue = "true")
public class ClickHouseConfig {

    @Bean
    public ClickHouseClient clickHouseClient(
            @Value("${app.clickhouse.url}") String url,
            @Value("${app.clickhouse.http-url:http://localhost:8123}") String httpUrl,
            @Value("${app.clickhouse.username}") String username,
            @Value("${app.clickhouse.password:}") String password) {

        if (!StringUtils.hasText(password)) {
            throw new IllegalStateException(
                    "CLICKHOUSE_PASSWORD 未配置：启用 ClickHouse 时必须提供，拒绝空密码启动");
        }

        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("com.clickhouse.jdbc.ClickHouseDriver");
        dataSource.setUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);

        return new ClickHouseClient(new JdbcTemplate(dataSource), httpUrl, username, password);
    }
}
