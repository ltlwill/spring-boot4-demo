package com.fourdspace.admin;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 应用启动类。
 *
 * <p>基于 Spring Boot 4.1.1，使用内置 Tomcat 作为 Web 容器。</p>
 *
 * @author 4dspace
 */
@SpringBootApplication
@MapperScan("com.fourdspace.admin.mapper")
public class AdminApplication {

    public static void main(String[] args) {
        SpringApplication.run(AdminApplication.class, args);
    }
}
