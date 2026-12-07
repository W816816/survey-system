package com.survey.common;

import com.survey.mapper.UserMapper;
import com.survey.model.do_.SysUser;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import javax.servlet.http.HttpServletResponse;

/**
 * 会话实时状态同步拦截器（DM-16 / DM-17 权限收口，order=0）：
 * <ul>
 *   <li>当请求携带已登录会话时，按 uid 主键查一次最新账号状态（同请求内防重入）；</li>
 *   <li>若账号已被禁用（{@code status != 1}）或不存在：立即吊销会话并打上禁用标记，
 *       后续鉴权拦截器对受保护 API 返回 401（提示账号已禁用），对页面路由放行 SPA 由守卫跳登录；</li>
 *   <li>若账号仍启用：实时同步最新的 {@code role} 与 {@code canPublish} 到会话，
 *       确保管理员授予/收回发布权后无需用户重新登录即可生效，消除旧会话越权窗口。</li>
 * </ul>
 */
public class SessionSyncInterceptor implements HandlerInterceptor {

    private static final String ATTR_SYNCED = SessionSyncInterceptor.class.getName() + ".SYNCED";

    private final UserMapper userMapper;

    public SessionSyncInterceptor(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (Boolean.TRUE.equals(request.getAttribute(ATTR_SYNCED))) {
            return true;
        }
        request.setAttribute(ATTR_SYNCED, Boolean.TRUE);

        HttpSession session = Sessions.current(request);
        if (session == null) {
            return true;
        }
        Long uid = Sessions.uid(request);
        if (uid == null) {
            return true;
        }

        SysUser user = userMapper.findById(uid);
        if (user == null || user.getStatus() != Constants.USER_STATUS_ENABLED) {
            session.invalidate();
            request.setAttribute(Sessions.ATTR_ACCOUNT_DISABLED, Boolean.TRUE);
            return true;
        }
        session.setAttribute(Constants.SESSION_ROLE, user.getRole());
        session.setAttribute(Constants.SESSION_CAN_PUBLISH, user.getCanPublish() == Constants.CAN_PUBLISH_YES);
        return true;
    }
}
