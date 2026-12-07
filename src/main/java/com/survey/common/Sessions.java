package com.survey.common;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

/**
 * 会话读取工具：登录态只存 uid / role / canPublish 三项（方案 §1.3），密码永不入会话。
 */
public final class Sessions {

    /** 请求级标记：本次请求原本携带会话，但因账号已禁用/不存在而被实时吊销。 */
    public static final String ATTR_ACCOUNT_DISABLED = Sessions.class.getName() + ".ACCOUNT_DISABLED";

    private Sessions() {
    }

    public static HttpSession current(HttpServletRequest request) {
        return request.getSession(false);
    }

    public static Long uid(HttpServletRequest request) {
        HttpSession session = current(request);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(Constants.SESSION_UID);
        return value instanceof Number ? ((Number) value).longValue() : null;
    }

    public static boolean isLoggedIn(HttpServletRequest request) {
        return uid(request) != null;
    }

    public static String role(HttpServletRequest request) {
        HttpSession session = current(request);
        Object value = session == null ? null : session.getAttribute(Constants.SESSION_ROLE);
        return value == null ? null : value.toString();
    }

    public static boolean isAdmin(HttpServletRequest request) {
        return Constants.ROLE_ADMIN.equals(role(request));
    }

    public static boolean canPublish(HttpServletRequest request) {
        HttpSession session = current(request);
        Object value = session == null ? null : session.getAttribute(Constants.SESSION_CAN_PUBLISH);
        return value != null && Boolean.TRUE.equals(value);
    }

    /** 未登录时抛 401（40101），供 Controller 内部兜底使用。 */
    public static long requireUid(HttpServletRequest request) {
        Long uid = uid(request);
        if (uid == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return uid;
    }

    public static boolean isAccountDisabled(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(ATTR_ACCOUNT_DISABLED));
    }

    public static String unauthorizedMessage(HttpServletRequest request) {
        return isAccountDisabled(request) ? "账号已被禁用，请重新登录" : ErrorCode.UNAUTHORIZED.msg();
    }
}
