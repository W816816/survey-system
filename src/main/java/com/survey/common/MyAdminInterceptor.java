package com.survey.common;

import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * can_publish 用户管理端 API 鉴权拦截器（方案 §4.1、§6.2；验收 DM-17）：
 * <ul>
 *   <li>覆盖 {@code /api/my-admin} 与 {@code /api/my-admin/**}（含不存在的路径）；</li>
 *   <li>未登录一律返回 401（40101）；</li>
 *   <li>已登录但既不是 ADMIN 也无 {@code can_publish} 权限的普通 USER 一律返回 403（40301），
 *       避免不存在路径绕过 Controller 检查直接落到 404。</li>
 * </ul>
 */
public class MyAdminInterceptor implements HandlerInterceptor {

    private final ResponseWriter writer = new ResponseWriter();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!Sessions.isLoggedIn(request)) {
            writer.write(response, ErrorCode.UNAUTHORIZED, Sessions.unauthorizedMessage(request));
            return false;
        }
        if (Sessions.isAdmin(request) || Sessions.canPublish(request)) {
            return true;
        }
        writer.write(response, ErrorCode.FORBIDDEN, "该账号未获得发布权限");
        return false;
    }
}
