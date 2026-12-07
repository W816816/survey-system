package com.survey.common;

import com.survey.mapper.UserMapper;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 拦截器注册（方案 §1.3、§2.2、§4.1；验收 DM-17）。
 *
 * <p>顺序：
 * <ol>
 *   <li>{@link SessionSyncInterceptor}（order=0）：实时校验会话账号启用态并同步最新 role/canPublish；</li>
 *   <li>{@link LoginInterceptor}（order=1）：拦 {@code /api/**} 标 {@code @RequireLogin} 的处理器，未登录 401；</li>
 *   <li>{@link AdminInterceptor}（order=2）：拦 {@code /admin/**} 与 {@code /api/admin/**}（含不存在路径），
 *       未登录 API 401 / 页面放行 SPA，已登录非 ADMIN 一律 403；</li>
 *   <li>{@link MyAdminInterceptor}（order=2）：拦 {@code /api/my-admin/**}（含不存在路径），
 *       未登录 401，无发布权 403。</li>
 * </ol>
 *
 * <p>页面路由本身由 {@link com.survey.web.PageController} 转发，静态资源不参与鉴权。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final UserMapper userMapper;

    public WebConfig(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SessionSyncInterceptor(userMapper))
                .addPathPatterns("/api/**", "/admin", "/admin/**", "/my-admin", "/my-admin/**")
                .order(0);
        registry.addInterceptor(new LoginInterceptor())
                .addPathPatterns("/api/**")
                .order(1);
        registry.addInterceptor(new AdminInterceptor())
                .addPathPatterns("/admin", "/admin/**", "/api/admin", "/api/admin/**")
                .order(2);
        registry.addInterceptor(new MyAdminInterceptor())
                .addPathPatterns("/api/my-admin", "/api/my-admin/**")
                .order(2);
    }
}
