package com.survey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.survey.mapper.UserMapper;
import com.survey.model.do_.SysUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * DM-01 集成测试（方案 §9 第 1 步验收）：注册 + 登录，连真实 MySQL（库 survey_system_test，§10）。
 *
 * <p>覆盖：口令只存 BCrypt 密文、注册显式写 can_publish=0（§4.2）、账号唯一（BR-01）、
 * 密码长度 8~32（§4.6）、任何响应不回显 password、会话属性与 401 口径（§1.3）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserMapper users;

    @Autowired
    private DataSource dataSource;

    private String username;
    private final String password = "It" + UUID.randomUUID().toString().replace("-", "").substring(0, 18);

    /** 先确认连的是测试库，否则后面全是无意义的失败（方案 §10：与主库隔离）。 */
    @BeforeEach
    void requireTestDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            assertThat(statement.executeQuery("SELECT COUNT(1) FROM sys_user").next()).isTrue();
            assertThat(connection.getCatalog()).isEqualTo("survey_system_test");
        }
    }

    @AfterEach
    void cleanup() {
        if (username != null) {
            users.deleteByUsername(username);
            username = null;
        }
    }

    private String credentials(String name, String secret) {
        ObjectNode node = JSON.createObjectNode();
        node.put("username", name);
        node.put("password", secret);
        return node.toString();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void registerThenLogin_storesOnlyBcrypt_andWritesCanPublishZero() throws Exception {
        username = "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);

        // 1) 注册（FR-01、DM-01）
        MvcResult registered = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode registerBody = json(registered);
        assertThat(registerBody.path("code").asInt()).isEqualTo(0);
        long uid = registerBody.path("data").path("uid").asLong();
        assertThat(uid).isPositive();
        assertThat(registered.getResponse().getContentAsString()).doesNotContain("password");

        // 2) 落库校验：BCrypt 密文 + can_publish=0 + role=USER + status=1（§4.2、BR-02）
        SysUser stored = users.findByUsername(username);
        assertThat(stored).isNotNull();
        assertThat(stored.getId().longValue()).isEqualTo(uid);
        assertThat(stored.getPassword()).startsWith("$2a$10$").isNotEqualTo(password);
        assertThat(stored.getRole()).isEqualTo("USER");
        assertThat(stored.getCanPublish()).isZero();
        assertThat(stored.getStatus()).isEqualTo(1);

        // 3) 登录返回三要素，绝不回显口令（§6.1、DM-01）
        MvcResult logged = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginData = json(logged).path("data");
        assertThat(loginData.path("uid").asLong()).isEqualTo(uid);
        assertThat(loginData.path("role").asText()).isEqualTo("USER");
        assertThat(loginData.path("canPublish").asBoolean()).isFalse();
        assertThat(loginData.has("password")).isFalse();

        // 4) 会话已建立：带 JSESSIONID 访问 /api/auth/me 应 200（§1.3）
        MockHttpSession session = (MockHttpSession) logged.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(session.getAttribute("uid")).isNotNull();
        assertThat(session.getAttribute("role")).isEqualTo("USER");
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void unauthenticatedRequests_get401_onProtectedApi() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateUsername_isRejected() throws Exception {
        username = "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, password)))
                .andExpect(status().isOk());

        MvcResult again = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, password)))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(json(again).path("code").asInt()).isEqualTo(40001);
    }

    @Test
    void shortPassword_andShortUsername_areRejected() throws Exception {
        username = "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, "short")))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("ab", password)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void wrongPassword_doesNotLeakUserAndKeepsHttp400() throws Exception {
        username = "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, password)))
                .andExpect(status().isOk());

        MvcResult bad = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, "WrongPassword123")))
                .andExpect(status().isBadRequest())
                .andReturn();
        JsonNode node = json(bad);
        assertThat(node.path("code").asInt()).isEqualTo(40001);
        assertThat(bad.getResponse().getContentAsString()).doesNotContain(password);
    }
}
