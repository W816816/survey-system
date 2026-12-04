package com.survey.service;

import com.survey.common.BizException;
import com.survey.common.Constants;
import com.survey.common.ErrorCode;
import com.survey.mapper.UserMapper;
import com.survey.model.do_.SysUser;
import com.survey.model.vo.LoginVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 注册 / 登录 / 登出（方案 §1.3、§4.2、§4.6、§6.1；验收 DM-01）。
 *
 * <p>要点：
 * <ul>
 *   <li>密码只存 BCrypt 密文（BR-02），任何返回值都不含 password；</li>
 *   <li>注册显式写 can_publish = 0，不依赖 DDL 的 DEFAULT 1（§4.2，不改表结构）；</li>
 *   <li>账号唯一性先查再插，并由 uk_username 唯一索引兜底（BR-01）；</li>
 *   <li>连续 5 次失败锁定 10 分钟，内存计数，重启清零（§4.6、§8 遗留 7）。</li>
 * </ul>
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserMapper users;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    /** 按 username 记失败次数与锁定时刻（§4.6）。 */
    private static final class FailCounter {
        private int fails;
        private long lockedUntil;
    }

    private final Map<String, FailCounter> failures = new ConcurrentHashMap<>();

    public AuthService(UserMapper userMapper) {
        this.users = userMapper;
    }

    /** 注册（FR-01、BR-01、BR-02、§4.2）：返回新用户 uid。 */
    public long register(String username, String password) {
        String name = requireUsername(username);
        requirePassword(password);
        if (users.existsByUsername(name)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(name);
        user.setPassword(encoder.encode(password));
        user.setRole(Constants.ROLE_USER);
        user.setCanPublish(Constants.CAN_PUBLISH_NO);
        user.setStatus(Constants.USER_STATUS_ENABLED);
        try {
            long uid = users.insert(user);
            log.info("registered uid={} username={}", uid, name);
            return uid;
        } catch (DuplicateKeyException ex) {
            // 并发注册同名：唯一索引兜底（BR-01）
            throw new BizException(ErrorCode.BAD_REQUEST, "用户名已存在");
        }
    }

    /** 登录（FR-01、§4.6）：校验通过返回会话所需三要素。 */
    public LoginVO login(String username, String password) {
        String name = username == null ? "" : username.trim();
        if (name.isEmpty() || password == null || password.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "用户名和密码不能为空");
        }
        FailCounter counter = failures.get(name);
        long now = System.currentTimeMillis();
        if (counter != null && counter.lockedUntil > now) {
            long leftMinutes = (counter.lockedUntil - now) / 60000L + 1;
            throw new BizException(ErrorCode.ACCOUNT_LOCKED, "密码错误次数过多，账号已锁定，请 " + leftMinutes + " 分钟后再试");
        }
        SysUser user = users.findByUsername(name);
        if (user == null || !encoder.matches(password, user.getPassword())) {
            recordFailure(name);
            throw new BizException(ErrorCode.BAD_REQUEST, "用户名或密码错误");
        }
        if (user.getStatus() != Constants.USER_STATUS_ENABLED) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }
        failures.remove(name);
        return new LoginVO(user.getId(), user.getRole(), user.getCanPublish() == Constants.CAN_PUBLISH_YES);
    }

    private void recordFailure(String username) {
        FailCounter counter = failures.computeIfAbsent(username, key -> new FailCounter());
        counter.fails++;
        if (counter.fails >= Constants.LOGIN_FAIL_LIMIT) {
            counter.lockedUntil = System.currentTimeMillis() + Constants.LOGIN_LOCK_MILLIS;
            counter.fails = 0;
            log.warn("account locked 10min: username={}", username);
        }
    }

    /** 测试/运维用：清空失败计数。 */
    public void resetFailures(String username) {
        failures.remove(username);
    }

    /** 仅测试注入用：当前是否处于锁定状态。 */
    public boolean isLocked(String username) {
        FailCounter counter = failures.get(username);
        return counter != null && counter.lockedUntil > System.currentTimeMillis();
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
}
