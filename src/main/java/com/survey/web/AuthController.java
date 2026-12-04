package com.survey.web;

import com.survey.common.ApiResult;
import com.survey.common.Constants;
import com.survey.common.RequireLogin;
import com.survey.model.dto.LoginDTO;
import com.survey.model.dto.RegisterDTO;
import com.survey.model.vo.LoginVO;
import com.survey.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 认证接口（方案 §6.1）：注册、登录、登出、当前登录态。
 *
 * <p>登录成功写会话三属性（§1.3）；{@code /api/auth/me} 供前端守卫刷新时恢复登录态，未登录返回 401。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ApiResult<Map<String, Object>> register(@RequestBody RegisterDTO dto) {
        long uid = authService.register(dto.getUsername(), dto.getPassword());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uid", uid);
        return ApiResult.ok(data);
    }

    @PostMapping("/login")
    public ApiResult<LoginVO> login(@RequestBody LoginDTO dto, HttpServletRequest request) {
        LoginVO vo = authService.login(dto.getUsername(), dto.getPassword());
        HttpSession session = request.getSession(true);
        session.setAttribute(Constants.SESSION_UID, vo.getUid());
        session.setAttribute(Constants.SESSION_ROLE, vo.getRole());
        session.setAttribute(Constants.SESSION_CAN_PUBLISH, vo.isCanPublish());
        return ApiResult.ok(vo);
    }

    @PostMapping("/logout")
    @RequireLogin
    public ApiResult<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ApiResult.ok();
    }

    @GetMapping("/me")
    @RequireLogin
    public ApiResult<LoginVO> me(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object uid = session.getAttribute(Constants.SESSION_UID);
        Object role = session.getAttribute(Constants.SESSION_ROLE);
        Object canPublish = session.getAttribute(Constants.SESSION_CAN_PUBLISH);
        return ApiResult.ok(new LoginVO(
                uid instanceof Number ? ((Number) uid).longValue() : null,
                role == null ? null : role.toString(),
                Boolean.TRUE.equals(canPublish)));
    }
}
