package com.survey.common;

import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 接口登录拦截（方案 §1.3、§2.2）：只拦 /api/** 中标记 {@link RequireLogin} 的处理器，
 * 未登录一律 401（40101），不做 302 —— 页面跳转由前端路由守卫负责。
 */
public class LoginInterceptor implements HandlerInterceptor {

    private final ResponseWriter writer = new ResponseWriter();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        HandlerMethod method = (HandlerMethod) handler;
        boolean required = method.hasMethodAnnotation(RequireLogin.class)
                || method.getBeanType().isAnnotationPresent(RequireLogin.class);
        if (!required) {
            return true;
        }
        if (Sessions.isLoggedIn(request)) {
            return true;
        }
        writer.write(response, ErrorCode.UNAUTHORIZED, Sessions.unauthorizedMessage(request));
        return false;
    }
}
