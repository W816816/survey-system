package com.survey.common;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 拦截器注册（方案 §1.3、§2.2）。顺序：先登录、后管理员，保证未登录拿到 401 而不是 403。
 *
 * <p>页面路由本身由 {@link com.survey.web.PageController} 转发，静态资源不参与鉴权。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginInterceptor())
                .addPathPatterns("/api/**")
                .order(1);
        registry.addInterceptor(new AdminInterceptor())
                .addPathPatterns("/admin/**", "/api/admin/**")
                .order(2);
    }
}
