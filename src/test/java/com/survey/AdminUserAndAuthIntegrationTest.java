package com.survey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.survey.common.Constants;
import com.survey.mapper.UserMapper;
import com.survey.model.do_.SysUser;
import com.survey.service.AuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * §9 第 7 步集成测试：用户管理（DM-16）+ 权限收口（DM-17）。
 *
 * <p>连真实 MySQL 测试库 {@code survey_system_test}，所有用例自造自清，绝不污染基线数据。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminUserAndAuthIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserMapper users;

    @Autowired
    private AuthService authService;

    @Autowired
    private DataSource dataSource;

    private final List<Long> surveyIds = new ArrayList<>();
    private final List<String> usernames = new ArrayList<>();

    private static final class Account {
        private final MockHttpSession session;
        private final long uid;
        private final String username;
        private final String password;

        private Account(MockHttpSession session, long uid, String username, String password) {
            this.session = session;
            this.uid = uid;
            this.username = username;
            this.password = password;
        }
    }

    @BeforeEach
    void requireTestDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            assertThat(statement.executeQuery("SELECT COUNT(1) FROM sys_user").next()).isTrue();
            assertThat(connection.getCatalog()).isEqualTo("survey_system_test");
        }
    }

    @AfterEach
    void cleanup() {
        if (!surveyIds.isEmpty()) {
            String in = placeholders(surveyIds.size());
            Object[] args = surveyIds.toArray();
            jdbc.update("DELETE FROM answer_detail WHERE sheet_id IN (SELECT id FROM answer_sheet WHERE survey_id IN ("
                    + in + "))", args);
            jdbc.update("DELETE FROM answer_sheet WHERE survey_id IN (" + in + ")", args);
            jdbc.update("DELETE FROM question_option WHERE question_id IN (SELECT id FROM question WHERE survey_id IN ("
                    + in + "))", args);
            jdbc.update("DELETE FROM question WHERE survey_id IN (" + in + ")", args);
            jdbc.update("DELETE FROM survey WHERE id IN (" + in + ")", args);
        }
        for (String name : usernames) {
            authService.resetFailures(name);
            users.deleteByUsername(name);
        }
        surveyIds.clear();
        usernames.clear();
    }

    private static String placeholders(int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            builder.append(i == 0 ? "?" : ",?");
        }
        return builder.toString();
    }

    private String uniqueName(String prefix) {
        String name = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        usernames.add(name);
        return name;
    }

    private String randomPassword() {
        return "Pw" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    }

    private Account registerAndLogin(boolean admin, boolean canPublish) throws Exception {
        String name = uniqueName(admin ? "adm_" : (canPublish ? "pub_" : "usr_"));
        String pwd = randomPassword();
        ObjectNode body = JSON.createObjectNode().put("username", name).put("password", pwd);
        MvcResult reg = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isOk())
                .andReturn();
        long uid = json(reg).path("data").path("uid").asLong();
        if (admin) {
            jdbc.update("UPDATE sys_user SET role = 'ADMIN' WHERE id = ?", uid);
        }
        if (canPublish) {
            jdbc.update("UPDATE sys_user SET can_publish = 1 WHERE id = ?", uid);
        }
        MockHttpSession session = loginAs(name, pwd);
        return new Account(session, uid, name, pwd);
    }

    private MockHttpSession loginAs(String username, String password) throws Exception {
        ObjectNode body = JSON.createObjectNode().put("username", username).put("password", password);
        MvcResult res = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode data(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode node = json(result);
        assertThat(node.path("code").asInt()).as("msg=" + node.path("msg").asText()).isZero();
        return node.path("data");
    }

    private JsonNode expectError(MvcResult result, int code, int httpStatus) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(httpStatus);
        JsonNode node = json(result);
        assertThat(node.path("code").asInt()).as("msg=" + node.path("msg").asText()).isEqualTo(code);
        return node;
    }

    private MvcResult as(MockHttpSession session, MockHttpServletRequestBuilder builder, Object body)
            throws Exception {
        builder.session(session);
        if (body == null) {
            return mvc.perform(builder).andReturn();
        }
        return mvc.perform(builder
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body instanceof String ? (String) body : JSON.writeValueAsString(body)))
                .andReturn();
    }

    /* ==================== DM-16：用户管理 ==================== */

    /** DM-16：管理员新增用户（默认值/角色/发布权/BCrypt/重名校验/参数校验）+ 列表筛选绝不返回 password。 */
    @Test
    void dm16_createAndListUsers_neverExposesPassword() throws Exception {
        Account admin = registerAndLogin(true, true);
        String mark = "s7_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);

        // 1) 默认值新增：role=USER, canPublish=false(0), status=1
        String normalName = mark + "_norm";
        usernames.add(normalName);
        String normalPwd = randomPassword();
        MvcResult createdRes = as(admin.session, post("/api/admin/users"),
                JSON.createObjectNode().put("username", normalName).put("password", normalPwd));
        JsonNode created = data(createdRes);
        assertThat(createdRes.getResponse().getContentAsString())
                .doesNotContain("password")
                .doesNotContain(normalPwd)
                .doesNotContain("$2a$");
        assertThat(created.path("username").asText()).isEqualTo(normalName);
        assertThat(created.path("role").asText()).isEqualTo("USER");
        assertThat(created.path("canPublish").asBoolean()).isFalse();
        assertThat(created.path("status").asInt()).isEqualTo(1);
        assertThat(created.path("createTime").asText()).isNotBlank();

        SysUser stored = users.findByUsername(normalName);
        assertThat(stored).isNotNull();
        assertThat(stored.getPassword()).startsWith("$2a$10$");
        assertThat(BCRYPT.matches(normalPwd, stored.getPassword())).isTrue();
        assertThat(stored.getCanPublish()).isZero();
        assertThat(stored.getStatus()).isEqualTo(1);

        // 新用户可直接用原密码登录
        MockHttpSession newUserSession = loginAs(normalName, normalPwd);
        assertThat(data(as(newUserSession, get("/api/auth/me"), null)).path("role").asText()).isEqualTo("USER");

        // 2) 指定 ADMIN + canPublish=true
        String admin2Name = mark + "_adm%1";
        usernames.add(admin2Name);
        JsonNode admin2 = data(as(admin.session, post("/api/admin/users"),
                JSON.createObjectNode()
                        .put("username", admin2Name)
                        .put("password", randomPassword())
                        .put("role", "ADMIN")
                        .put("canPublish", true)));
        assertThat(admin2.path("role").asText()).isEqualTo("ADMIN");
        assertThat(admin2.path("canPublish").asBoolean()).isTrue();

        // 3) 唯一性冲突 + 参数边界校验
        expectError(as(admin.session, post("/api/admin/users"),
                JSON.createObjectNode().put("username", normalName).put("password", randomPassword())), 40001, 400);
        expectError(as(admin.session, post("/api/admin/users"),
                JSON.createObjectNode().put("username", "ab").put("password", randomPassword())), 40001, 400);
        expectError(as(admin.session, post("/api/admin/users"),
                JSON.createObjectNode().put("username", mark + "_shortpw").put("password", "1234567")), 40001, 400);
        expectError(as(admin.session, post("/api/admin/users"),
                JSON.createObjectNode().put("username", mark + "_badrole").put("password", randomPassword())
                        .put("role", "SUPER")), 40001, 400);

        // 4) 列表筛选（含 % 字面转义、role/status 筛选）且绝不泄露 password
        MvcResult listRes = as(admin.session, get("/api/admin/users").param("keyword", mark), null);
        JsonNode listData = data(listRes);
        assertThat(listRes.getResponse().getContentAsString())
                .doesNotContain("password")
                .doesNotContain("$2a$");
        assertThat(listData.path("total").asLong()).isEqualTo(2);

        JsonNode escaped = data(as(admin.session, get("/api/admin/users").param("keyword", mark + "_adm%1"), null));
        assertThat(escaped.path("total").asLong()).isEqualTo(1);
        assertThat(escaped.path("list").get(0).path("username").asText()).isEqualTo(admin2Name);

        JsonNode onlyAdmin = data(as(admin.session,
                get("/api/admin/users").param("keyword", mark).param("role", "ADMIN"), null));
        assertThat(onlyAdmin.path("total").asLong()).isEqualTo(1);

        expectError(as(admin.session, get("/api/admin/users").param("role", "GUEST"), null), 40001, 400);
        expectError(as(admin.session, get("/api/admin/users").param("status", "2"), null), 40001, 400);
    }

    /** DM-16：禁用/启用用户 —— 禁用后旧会话实时失效且新登录被拒，禁止管理员禁用自己。 */
    @Test
    void dm16_disableUser_blocksLoginAndInvalidatesSession_andForbidsDisablingSelf() throws Exception {
        Account admin = registerAndLogin(true, true);
        Account target = registerAndLogin(false, true);

        // 管理员不能禁用自己
        expectError(as(admin.session, put("/api/admin/users/" + admin.uid + "/status"),
                JSON.createObjectNode().put("status", 0)), 40001, 400);
        assertThat(users.findById(admin.uid).getStatus()).isEqualTo(1);

        // 非法 status 与不存在用户
        expectError(as(admin.session, put("/api/admin/users/" + target.uid + "/status"),
                JSON.createObjectNode().put("status", 9)), 40001, 400);
        expectError(as(admin.session, put("/api/admin/users/99999999/status"),
                JSON.createObjectNode().put("status", 0)), 40401, 404);

        // 禁用 target
        JsonNode disabled = data(as(admin.session, put("/api/admin/users/" + target.uid + "/status"),
                JSON.createObjectNode().put("status", 0)));
        assertThat(disabled.path("status").asInt()).isEqualTo(0);

        // 1) target 原有会话立即失效（调用受保护接口返回 40101）
        expectError(as(target.session, get("/api/auth/me"), null), 40101, 401);
        expectError(as(target.session, get("/api/my-admin/surveys"), null), 40101, 401);

        // 2) target 重新登录被拒（40301 账号已被禁用）
        MvcResult deniedLogin = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.createObjectNode()
                                .put("username", target.username)
                                .put("password", target.password)
                                .toString()))
                .andReturn();
        JsonNode err = expectError(deniedLogin, 40301, 403);
        assertThat(err.path("msg").asText()).contains("禁用");

        // 3) 重新启用后可正常登录
        JsonNode enabled = data(as(admin.session, put("/api/admin/users/" + target.uid + "/status"),
                JSON.createObjectNode().put("status", 1)));
        assertThat(enabled.path("status").asInt()).isEqualTo(1);
        loginAs(target.username, target.password);
    }

    /** DM-16：重置密码 —— BCrypt 入库、不回显不回传、旧密失效新密生效、清理失败锁定。 */
    @Test
    void dm16_resetPassword_storesBcrypt_neverEchoes_andClearsLockout() throws Exception {
        Account admin = registerAndLogin(true, true);
        Account target = registerAndLogin(false, false);

        // 故意连续输错 5 次触发锁定（§4.6）
        for (int i = 0; i < Constants.LOGIN_FAIL_LIMIT; i++) {
            expectError(mvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(JSON.createObjectNode()
                                    .put("username", target.username)
                                    .put("password", "WrongPass999")
                                    .toString()))
                    .andReturn(), 40001, 400);
        }
        assertThat(authService.isLocked(target.username)).isTrue();

        // 参数长度校验与不存在用户
        expectError(as(admin.session, put("/api/admin/users/" + target.uid + "/reset-password"),
                JSON.createObjectNode().put("password", "short")), 40001, 400);
        expectError(as(admin.session, put("/api/admin/users/99999999/reset-password"),
                JSON.createObjectNode().put("password", randomPassword())), 40401, 404);

        // 重置为新密码
        String newPwd = randomPassword();
        MvcResult resetRes = as(admin.session, put("/api/admin/users/" + target.uid + "/reset-password"),
                JSON.createObjectNode().put("password", newPwd));
        data(resetRes);
        String rawBody = resetRes.getResponse().getContentAsString();
        assertThat(rawBody).doesNotContain(newPwd).doesNotContain(target.password).doesNotContain("password");

        // 落库已是新 BCrypt 密文，且锁定已解除
        SysUser after = users.findById(target.uid);
        assertThat(after.getPassword()).startsWith("$2a$10$");
        assertThat(BCRYPT.matches(newPwd, after.getPassword())).isTrue();
        assertThat(BCRYPT.matches(target.password, after.getPassword())).isFalse();
        assertThat(authService.isLocked(target.username)).isFalse();

        // 旧密码登录失败，新密码登录成功
        expectError(mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.createObjectNode()
                                .put("username", target.username)
                                .put("password", target.password)
                                .toString()))
                .andReturn(), 40001, 400);
        loginAs(target.username, newPwd);
    }

    /** DM-16 & DM-17：授予/收回 can_publish —— 旧会话实时生效，收回后立即不可访问 /api/my-admin/**。 */
    @Test
    void dm16_toggleCanPublish_takesEffectImmediatelyOnExistingSession() throws Exception {
        Account admin = registerAndLogin(true, true);
        Account user = registerAndLogin(false, false);

        // 初始无发布权：访问 /api/my-admin/surveys → 40301
        expectError(as(user.session, get("/api/my-admin/surveys"), null), 40301, 403);

        // 管理员授予发布权
        JsonNode granted = data(as(admin.session, put("/api/admin/users/" + user.uid + "/can-publish"),
                JSON.createObjectNode().put("canPublish", true)));
        assertThat(granted.path("canPublish").asBoolean()).isTrue();
        assertThat(users.findById(user.uid).getCanPublish()).isEqualTo(1);

        // 无需重登：旧会话调 /api/auth/me 立刻看到 canPublish=true，且可访问 /api/my-admin/surveys
        assertThat(data(as(user.session, get("/api/auth/me"), null)).path("canPublish").asBoolean()).isTrue();
        data(as(user.session, get("/api/my-admin/surveys"), null));

        // 管理员收回发布权
        JsonNode revoked = data(as(admin.session, put("/api/admin/users/" + user.uid + "/can-publish"),
                JSON.createObjectNode().put("canPublish", false)));
        assertThat(revoked.path("canPublish").asBoolean()).isFalse();
        assertThat(users.findById(user.uid).getCanPublish()).isZero();

        // 旧会话立即被拒绝访问 /api/my-admin/surveys（消除越权窗口）
        assertThat(data(as(user.session, get("/api/auth/me"), null)).path("canPublish").asBoolean()).isFalse();
        expectError(as(user.session, get("/api/my-admin/surveys"), null), 40301, 403);

        // 参数缺失与不存在用户
        expectError(as(admin.session, put("/api/admin/users/" + user.uid + "/can-publish"), "{}"), 40001, 400);
        expectError(as(admin.session, put("/api/admin/users/99999999/can-publish"),
                JSON.createObjectNode().put("canPublish", true)), 40401, 404);
    }

    /* ==================== DM-17：权限收口 ==================== */

    /** DM-17：未登录访页面 /admin/** 放行 SPA，访 /api/admin/** 及 /api/my-admin/**（含不存在路径）返回 401。 */
    @Test
    void dm17_unauthenticated_pageForwardsToSpa_andApisReturn401IncludingNonexistent() throws Exception {
        // 页面层 forward:/index.html（§1.3 M2 唯一口径）
        mvc.perform(get("/admin")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/admin/users")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/admin/nonexistent")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/my-admin/surveys")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));

        // API 层一律 40101（含不存在路径）
        expectError(mvc.perform(get("/api/admin/users")).andReturn(), 40101, 401);
        expectError(mvc.perform(get("/api/admin/nonexistent")).andReturn(), 40101, 401);
        expectError(mvc.perform(post("/api/admin/nonexistent")).andReturn(), 40101, 401);
        expectError(mvc.perform(get("/api/my-admin/surveys")).andReturn(), 40101, 401);
        expectError(mvc.perform(get("/api/my-admin/nonexistent")).andReturn(), 40101, 401);
        expectError(mvc.perform(post("/api/my-admin/nonexistent")).andReturn(), 40101, 401);
    }

    /** DM-17 / BR-13：已登录非 ADMIN（含 can_publish=1 用户）访问 /admin/** 与 /api/admin/** 一律 403（含不存在路径）。 */
    @Test
    void dm17_nonAdmin_gets403OnAdminPagesAndApisIncludingNonexistent() throws Exception {
        Account normalUser = registerAndLogin(false, false);
        Account publisher = registerAndLogin(false, true);
        Account admin = registerAndLogin(true, true);

        for (Account nonAdmin : new Account[]{normalUser, publisher}) {
            // 页面路径（含根路径与不存在路径）一律 403
            expectError(as(nonAdmin.session, get("/admin"), null), 40301, 403);
            expectError(as(nonAdmin.session, get("/admin/users"), null), 40301, 403);
            expectError(as(nonAdmin.session, get("/admin/nonexistent"), null), 40301, 403);

            // API 路径（含用户管理与不存在路径）一律 403
            expectError(as(nonAdmin.session, get("/api/admin/users"), null), 40301, 403);
            expectError(as(nonAdmin.session, post("/api/admin/users"),
                    JSON.createObjectNode().put("username", "should_not_create").put("password", randomPassword())),
                    40301, 403);
            expectError(as(nonAdmin.session, get("/api/admin/nonexistent"), null), 40301, 403);
            expectError(as(nonAdmin.session, post("/api/admin/nonexistent"), null), 40301, 403);
        }

        // 无 can_publish 的普通 USER 访问 /api/my-admin/nonexistent 也必须是 403（不是 404）
        expectError(as(normalUser.session, get("/api/my-admin/nonexistent"), null), 40301, 403);
        expectError(as(normalUser.session, post("/api/my-admin/nonexistent"), null), 40301, 403);

        // ADMIN 访问 /admin/users 页面正常放行给 SPA
        mvc.perform(get("/admin/users").session(admin.session))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));
    }

    /** DM-17 / §4.1：/my-admin/** 全端点归属校验（含通过 questionId / optionId 反查所属问卷）。 */
    @Test
    void dm17_myAdmin_strictOwnershipAcrossSurveysQuestionsAndOptions() throws Exception {
        Account publisherA = registerAndLogin(false, true);
        Account publisherB = registerAndLogin(false, true);

        // B 创建自己的问卷 + 2 道题（含选项）
        long bSurveyId = data(as(publisherB.session, post("/api/my-admin/surveys"),
                JSON.createObjectNode().put("title", "B 的专属问卷").put("description", "归属测试")))
                .path("id").asLong();
        surveyIds.add(bSurveyId);

        ArrayNode batch = JSON.createArrayNode();
        ObjectNode q1 = JSON.createObjectNode().put("type", Constants.Q_TYPE_SINGLE)
                .put("title", "B 的单选题").put("required", true);
        q1.putArray("options").add("选项A").add("选项B");
        ObjectNode q2 = JSON.createObjectNode().put("type", Constants.Q_TYPE_TEXT)
                .put("title", "B 的填空题").put("required", false);
        batch.add(q1).add(q2);
        data(as(publisherB.session, post("/api/my-admin/surveys/" + bSurveyId + "/questions/batch"), batch));

        JsonNode bQuestions = data(as(publisherB.session, get("/api/my-admin/surveys/" + bSurveyId + "/questions"), null));
        long bQuestion1Id = bQuestions.get(0).path("id").asLong();
        long bQuestion2Id = bQuestions.get(1).path("id").asLong();
        long bOption1Id = bQuestions.get(0).path("options").get(0).path("id").asLong();

        // A 创建自己的问卷
        long aSurveyId = data(as(publisherA.session, post("/api/my-admin/surveys"),
                JSON.createObjectNode().put("title", "A 的专属问卷")))
                .path("id").asLong();
        surveyIds.add(aSurveyId);

        // 1) A 列表只能看到 A 自己的问卷，绝对看不到 B 的问卷
        JsonNode aList = data(as(publisherA.session, get("/api/my-admin/surveys?size=100"), null));
        assertThat(aList.path("total").asLong()).isEqualTo(1);
        assertThat(aList.path("list").get(0).path("id").asLong()).isEqualTo(aSurveyId);

        // 2) A 试图越权访问/操作 B 的问卷所有端点 → 一律 40401
        expectError(as(publisherA.session, get("/api/my-admin/surveys/" + bSurveyId), null), 40401, 404);
        expectError(as(publisherA.session, put("/api/my-admin/surveys/" + bSurveyId),
                JSON.createObjectNode().put("title", "篡改标题")), 40401, 404);
        expectError(as(publisherA.session, delete("/api/my-admin/surveys/" + bSurveyId), null), 40401, 404);
        expectError(as(publisherA.session, post("/api/my-admin/surveys/" + bSurveyId + "/publish"), null), 40401, 404);
        expectError(as(publisherA.session, post("/api/my-admin/surveys/" + bSurveyId + "/close"), null), 40401, 404);
        expectError(as(publisherA.session, post("/api/my-admin/surveys/" + bSurveyId + "/reopen"), null), 40401, 404);
        expectError(as(publisherA.session, get("/api/my-admin/surveys/" + bSurveyId + "/questions"), null), 40401, 404);
        expectError(as(publisherA.session, post("/api/my-admin/surveys/" + bSurveyId + "/questions/batch"), batch),
                40401, 404);

        // 3) A 试图通过 questionId / optionId 直接越权修改/删除/移序 B 的题目和选项 → 一律 40401
        expectError(as(publisherA.session, put("/api/my-admin/questions/" + bQuestion1Id),
                JSON.createObjectNode().put("title", "越权改题干").put("required", true)), 40401, 404);
        expectError(as(publisherA.session, delete("/api/my-admin/questions/" + bQuestion1Id), null), 40401, 404);
        expectError(as(publisherA.session, post("/api/my-admin/questions/" + bQuestion2Id + "/move?dir=up"), null),
                40401, 404);
        expectError(as(publisherA.session, post("/api/my-admin/questions/" + bQuestion1Id + "/options"),
                JSON.createObjectNode().put("content", "越权加选项")), 40401, 404);
        expectError(as(publisherA.session, put("/api/my-admin/options/" + bOption1Id),
                JSON.createObjectNode().put("content", "越权改选项")), 40401, 404);
        expectError(as(publisherA.session, delete("/api/my-admin/options/" + bOption1Id), null), 40401, 404);

        // 4) 验证 B 的数据毫发无损
        assertThat(jdbc.queryForObject("SELECT title FROM survey WHERE id = ?", String.class, bSurveyId))
                .isEqualTo("B 的专属问卷");
        assertThat(jdbc.queryForObject("SELECT title FROM question WHERE id = ?", String.class, bQuestion1Id))
                .isEqualTo("B 的单选题");
        assertThat(jdbc.queryForObject("SELECT content FROM question_option WHERE id = ?", String.class, bOption1Id))
                .isEqualTo("选项A");
    }
}
