package com.survey.common;

import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 管理端鉴权（方案 §1.3 唯一口径、§4.1、BR-13）：
 * <ul>
 *   <li>未登录：{@code /api/admin/**} 返回 401；页面路径（{@code /admin/**}）放行给 SPA，
 *       由前端路由守卫跳 {@code /login?redirect=} —— 页面层不做 302（V1.0 口径已作废）。</li>
 *   <li>已登录但 {@code role != ADMIN}：页面与接口一律 403（40301），不看路径是否真实存在。</li>
 * </ul>
 * 注意：{@code /my-admin/**} 不在此拦截范围内，can_publish 用户走独立入口（§4.1）。
 */
public class AdminInterceptor implements HandlerInterceptor {

    private final ResponseWriter writer = new ResponseWriter();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Long uid = Sessions.uid(request);
        if (uid == null) {
            if (isApi(request)) {
                writer.write(response, ErrorCode.UNAUTHORIZED, Sessions.unauthorizedMessage(request));
                return false;
            }
            return true;
        }
        if (Sessions.isAdmin(request)) {
            return true;
        }
        writer.write(response, ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.msg());
        return false;
    }

    private boolean isApi(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/api/");
    }
}
