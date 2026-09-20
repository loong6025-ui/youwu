package com.example.youwu.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置。
 *
 * 相对原实现的改动：
 *   原代码手写了 sqlSessionFactory() 和 sqlSessionTemplate() 两个 Bean，
 *   注释写着"解决 Spring Boot 4.x 自动配置不兼容问题"——那是用
 *   mybatis-plus-spring-boot3-starter 硬凑 Boot 4 留下的补丁。
 *   换成 mybatis-plus-spring-boot4-starter 后，官方自动配置即可正常工作，
 *   两个手写 Bean 已删除。手写 SqlSessionFactory 会绕过官方自动配置，
 *   导致后续接入事务、多数据源时出现难以排查的问题。
 */
@Configuration
public class MyBatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}
