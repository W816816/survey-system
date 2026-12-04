package com.survey;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.ServletComponentScan;

/**
 * 在线问卷平台启动类（技术方案 §2.2）。
 *
 * <p>数据访问只用 JdbcTemplate，不引 ORM（§1.2）；鉴权用 HttpSession + 拦截器，
 * 不引 Spring Security 全家桶，只用它的 BCrypt 实现（§1.3）。
 */
@SpringBootApplication
@ServletComponentScan
public class SurveyApplication {

    public static void main(String[] args) {
        SpringApplication.run(SurveyApplication.class, args);
    }
}
