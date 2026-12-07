package com.survey.service;

import com.survey.common.BizException;
import com.survey.common.Constants;
import com.survey.common.ErrorCode;
import com.survey.mapper.UserMapper;
import com.survey.model.do_.SysUser;
import com.survey.model.dto.UserCreateDTO;
import com.survey.model.vo.AdminUserVO;
import com.survey.model.vo.PageVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理员用户管理服务（方案 §6.2、§9 第 7 步；需求 FR-17、BR-01、BR-02、§4.2、§4.6；验收 DM-16）。
 *
 * <p>要点：
 * <ul>
 *   <li>任何返回对象均使用 {@link AdminUserVO}，绝不含 {@code password} 字段；</li>
 *   <li>新增用户密码与重置密码均要求 8~32 位，统一使用 BCrypt 加密入库且不回显；</li>
 *   <li>用户名唯一性先查后插，再捕获 {@link DuplicateKeyException} 转 40001 兜底；</li>
 *   <li>禁止管理员禁用当前登录的自身账号，避免自锁出管理端。</li>
 * </ul>
 */
@Service
public class AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);

    private final UserMapper users;
    private final AuthService authService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AdminUserService(UserMapper users, AuthService authService) {
        this.users = users;
        this.authService = authService;
    }

    /** FR-17/DM-16：用户分页列表，支持按用户名关键词、角色、状态筛选。 */
    public PageVO<AdminUserVO> list(String keyword, String role, Integer status, int page, int size) {
        int safePage = page < 1 ? Constants.DEFAULT_PAGE : page;
        int safeSize = size < 1 || size > Constants.MAX_SIZE ? Constants.DEFAULT_SIZE : size;
        Map<String, Object> filters = buildFilters(keyword, role, status);
        long total = users.count(filters);
        List<AdminUserVO> list = new ArrayList<>();
        if (total > 0) {
            for (SysUser user : users.list(filters, safeSize, (safePage - 1) * (long) safeSize)) {
                list.add(toVO(user));
            }
        }
        return new PageVO<>(list, total, safePage, safeSize);
    }

    /** FR-17/DM-16：管理员新增用户（默认 role=USER、canPublish=0、status=1）。 */
    public AdminUserVO create(UserCreateDTO dto) {
        if (dto == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        }
        String username = requireUsername(dto.getUsername());
        requirePassword(dto.getPassword());
        String role = normalizeRole(dto.getRole());
        int canPublish = Boolean.TRUE.equals(dto.getCanPublish())
                ? Constants.CAN_PUBLISH_YES : Constants.CAN_PUBLISH_NO;

        if (users.existsByUsername(username)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "用户名已存在");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(encoder.encode(dto.getPassword()));
        user.setRole(role);
        user.setCanPublish(canPublish);
        user.setStatus(Constants.USER_STATUS_ENABLED);

        long id;
        try {
            id = users.insert(user);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "用户名已存在");
        }
        log.info("admin created user id={} username={} role={} canPublish={}", id, username, role, canPublish);
        return toVO(requireUser(id));
    }

    /** FR-17/DM-16：启用/禁用用户（status 只能为 0 或 1；禁止禁用自己）。 */
    public AdminUserVO updateStatus(long operatorUid, long targetId, Integer status) {
        if (status == null
                || (status != Constants.USER_STATUS_DISABLED && status != Constants.USER_STATUS_ENABLED)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "状态取值只能是 0 禁用 / 1 启用");
        }
        SysUser target = requireUser(targetId);
        if (operatorUid == targetId && status == Constants.USER_STATUS_DISABLED) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不能禁用当前登录的管理员账号");
        }
        users.updateStatus(targetId, status);
        log.info("admin uid={} updated user id={} ({}) status={}",
                operatorUid, targetId, target.getUsername(), status);
        return toVO(requireUser(targetId));
    }

    /** FR-17/DM-16/§4.6：重置密码（8~32 位，BCrypt 存入，不回显不回传，同时清理失败锁定）。 */
    public void resetPassword(long operatorUid, long targetId, String newPassword) {
        requirePassword(newPassword);
        SysUser target = requireUser(targetId);
        users.updatePassword(targetId, encoder.encode(newPassword));
        authService.resetFailures(target.getUsername());
        log.info("admin uid={} reset password for user id={} ({})", operatorUid, targetId, target.getUsername());
    }

    /** FR-17/DM-16/§4.2：授予或收回发布权（can_publish 0/1）。 */
    public AdminUserVO updateCanPublish(long operatorUid, long targetId, Boolean canPublish) {
        if (canPublish == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "canPublish 不能为空");
        }
        SysUser target = requireUser(targetId);
        int flag = canPublish ? Constants.CAN_PUBLISH_YES : Constants.CAN_PUBLISH_NO;
        users.updateCanPublish(targetId, flag);
        log.info("admin uid={} updated user id={} ({}) canPublish={}",
                operatorUid, targetId, target.getUsername(), flag);
        return toVO(requireUser(targetId));
    }

    /* ---------------- 内部辅助 ---------------- */

    private SysUser requireUser(long id) {
        SysUser user = users.findById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    private Map<String, Object> buildFilters(String keyword, String role, Integer status) {
        Map<String, Object> filters = new LinkedHashMap<>();
        String trimmedKeyword = keyword == null ? "" : keyword.trim();
        if (!trimmedKeyword.isEmpty()) {
            filters.put("keyword", "%" + likeEscape(trimmedKeyword) + "%");
        }
        String trimmedRole = role == null ? "" : role.trim();
        if (!trimmedRole.isEmpty()) {
            if (!Constants.ROLE_ADMIN.equals(trimmedRole) && !Constants.ROLE_USER.equals(trimmedRole)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "角色取值只能是 USER 或 ADMIN");
            }
            filters.put("role", trimmedRole);
        }
        if (status != null) {
            if (status != Constants.USER_STATUS_DISABLED && status != Constants.USER_STATUS_ENABLED) {
                throw new BizException(ErrorCode.BAD_REQUEST, "状态取值只能是 0 禁用 / 1 启用");
            }
            filters.put("status", status);
        }
        return filters;
    }

    private static String likeEscape(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private String requireUsername(String username) {
        String name = username == null ? "" : username.trim();
        int length = name.codePointCount(0, name.length());
        if (length < Constants.USERNAME_MIN || length > Constants.USERNAME_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "用户名长度需为 " + Constants.USERNAME_MIN + "~" + Constants.USERNAME_MAX + " 位");
        }
        return name;
    }

    private void requirePassword(String password) {
        if (password == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "密码不能为空");
        }
        int length = password.codePointCount(0, password.length());
        if (length < Constants.PASSWORD_MIN || length > Constants.PASSWORD_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "密码长度需为 " + Constants.PASSWORD_MIN + "~" + Constants.PASSWORD_MAX + " 位");
        }
    }

    private String normalizeRole(String rawRole) {
        if (rawRole == null || rawRole.trim().isEmpty()) {
            return Constants.ROLE_USER;
        }
        String role = rawRole.trim();
        if (!Constants.ROLE_USER.equals(role) && !Constants.ROLE_ADMIN.equals(role)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "角色取值只能是 USER 或 ADMIN");
        }
        return role;
    }

    private static AdminUserVO toVO(SysUser user) {
        AdminUserVO vo = new AdminUserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRole(user.getRole());
        vo.setCanPublish(user.getCanPublish() == Constants.CAN_PUBLISH_YES);
        vo.setStatus(user.getStatus());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }
}
