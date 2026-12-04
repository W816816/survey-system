package com.survey.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * SPA 页面转发（方案 §2.1）。
 *
 * <p>Vue Router 用 createWebHistory，刷新深层路由会打到后端，需要转发到构建产物 index.html。
 * <b>转发白名单必须与 §2.3 的全部前端路由一一对应：新增路由时同步在这里加 pattern，
 * 否则该路由刷新/直链会 404</b>（质检官评审 M1 即此项）。
 *
 * <p>页面层不做 302 跳登录（§1.3 唯一口径，V1.0 口径作废）：未登录一律放行给 SPA，
 * 由前端路由守卫跳 /login?redirect=；已登录非 ADMIN 访 /admin/** 由 AdminInterceptor 403。
 */
@Controller
public class PageController {

    @GetMapping({
            "/",
            "/login",
            "/my",
            "/admin/**",
            "/my-admin/**",
            "/answer/**",
            "/result/**",
            "/403",
            "/404"
    })
    public String forwardToSpa() {
        return "forward:/index.html";
    }
}
