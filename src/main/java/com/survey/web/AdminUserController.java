package com.survey.web;

import com.survey.common.ApiResult;
import com.survey.common.RequireLogin;
import com.survey.common.Sessions;
import com.survey.model.dto.ResetPasswordDTO;
import com.survey.model.dto.UserCanPublishDTO;
import com.survey.model.dto.UserCreateDTO;
import com.survey.model.dto.UserStatusDTO;
import com.survey.model.vo.AdminUserVO;
import com.survey.model.vo.PageVO;
import com.survey.service.AdminUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

/**
 * 管理员用户管理接口 {@code /api/admin/users/**}（方案 §6.2、§9 第 7 步；验收 DM-16）。
 *
 * <p>入口权限由 {@code AdminInterceptor} 严格保障：未登录 40101，已登录非 ADMIN 一律 40301（BR-13）。
 */
@RestController
@RequestMapping("/api/admin/users")
@RequireLogin
public class AdminUserController {

    private final AdminUserService userService;

    public AdminUserController(AdminUserService userService) {
        this.userService = userService;
    }

    /** FR-17/DM-16：用户列表（支持关键词、角色、状态筛选与分页；绝不返回 password）。 */
    @GetMapping
    public ApiResult<PageVO<AdminUserVO>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "role", required = false) String role,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return ApiResult.ok(userService.list(keyword, role, status, page, size));
    }

    /** FR-17/DM-16：管理员新增用户。 */
    @PostMapping
    public ApiResult<AdminUserVO> create(@RequestBody UserCreateDTO dto) {
        return ApiResult.ok(userService.create(dto));
    }

    /** FR-17/DM-16：启用/禁用用户（status 0/1）。 */
    @PutMapping("/{id}/status")
    public ApiResult<AdminUserVO> updateStatus(@PathVariable("id") long id,
                                               @RequestBody UserStatusDTO dto,
                                               HttpServletRequest request) {
        long operatorUid = Sessions.requireUid(request);
        Integer status = dto == null ? null : dto.getStatus();
        return ApiResult.ok(userService.updateStatus(operatorUid, id, status));
    }

    /** FR-17/DM-16/§4.6：重置密码（BCrypt 存入，不回显不回传密码）。 */
    @PutMapping("/{id}/reset-password")
    public ApiResult<Void> resetPassword(@PathVariable("id") long id,
                                         @RequestBody ResetPasswordDTO dto,
                                         HttpServletRequest request) {
        long operatorUid = Sessions.requireUid(request);
        String password = dto == null ? null : dto.getPassword();
        userService.resetPassword(operatorUid, id, password);
        return ApiResult.ok();
    }

    /** FR-17/DM-16/§4.2：授予/收回发布权（can_publish 0/1）。 */
    @PutMapping("/{id}/can-publish")
    public ApiResult<AdminUserVO> updateCanPublish(@PathVariable("id") long id,
                                                   @RequestBody UserCanPublishDTO dto,
                                                   HttpServletRequest request) {
        long operatorUid = Sessions.requireUid(request);
        Boolean canPublish = dto == null ? null : dto.getCanPublish();
        return ApiResult.ok(userService.updateCanPublish(operatorUid, id, canPublish));
    }
}
