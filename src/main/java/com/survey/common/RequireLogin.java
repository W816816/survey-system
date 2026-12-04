package com.survey.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记「必须登录」的接口方法或 Controller（方案 §1.3）。
 * LoginInterceptor 只对带本注解的 /api/** 处理器返回 401，游客可浏览的接口不加即可。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireLogin {
}
