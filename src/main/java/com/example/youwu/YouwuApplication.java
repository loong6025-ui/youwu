package com.example.youwu;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.example.youwu.mapper")
public class YouwuApplication {
	public static void main(String[] args) {
		SpringApplication.run(YouwuApplication.class, args);
	}
}