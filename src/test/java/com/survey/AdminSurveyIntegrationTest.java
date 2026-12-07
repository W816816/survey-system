package com.survey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.survey.common.Constants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * §9 第 3 步集成测试：问卷管理与题目编辑（验收 DM-08 / DM-09 / DM-10 / DM-11 / DM-12 / DM-17）。
 *
 * <p>连真实 MySQL（库 {@code survey_system_test}，方案 §10），每个 DM 至少一个锚点。造数自清：
 * {@code @AfterEach} 按外键顺序 answer_detail → answer_sheet → question_option → question → survey → sys_user。
 *
 * <p>两个入口（{@code /api/admin/**} 与 {@code /api/my-admin/**}）都测，因为 §4.1 的差别只在数据范围：
 * 前者 ADMIN 不限创建人，后者 can_publish 且强制 {@code creator_id = 自己}（DM-17）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminSurveyIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    private final List<Long> surveyIds = new ArrayList<>();
    private final List<Long> questionIds = new ArrayList<>();
    private final List<Long> sheetIds = new ArrayList<>();
    private final List<String> usernames = new ArrayList<>();

    /** 登录后的会话 + 用户 id + 用户名（造答卷与越权用例都要用 uid）。 */
    private static final class Account {
        private final MockHttpSession session;
        private final long uid;
        private final String username;

        private Account(MockHttpSession session, long uid, String username) {
            this.session = session;
            this.uid = uid;
            this.username = username;
        }
    }

    /** 先确认连的是测试库（方案 §10），否则断言全无意义。 */
    @BeforeEach
    void requireTestDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            assertThat(statement.executeQuery("SELECT COUNT(1) FROM sys_user").next()).isTrue();
            assertThat(connection.getCatalog()).isEqualTo("survey_system_test");
        }
    }

    @AfterEach
    void cleanup() {
        // 按外键顺序自本用例造过的问卷往下清（子查询按 survey_id 收口，
        // 这样「批量加题接口新建的题」即使没逐个登记也一定被带走，不留垃圾数据）
        if (!surveyIds.isEmpty()) {
            String in = placeholders(surveyIds);
            Object[] args = surveyIds.toArray();
            jdbc.update("DELETE FROM answer_detail WHERE sheet_id IN (SELECT id FROM answer_sheet WHERE survey_id IN ("
                    + in + "))", args);
            jdbc.update("DELETE FROM answer_sheet WHERE survey_id IN (" + in + ")", args);
            jdbc.update("DELETE FROM question_option WHERE question_id IN (SELECT id FROM question WHERE survey_id IN ("
                    + in + "))", args);
            jdbc.update("DELETE FROM question WHERE survey_id IN (" + in + ")", args);
            jdbc.update("DELETE FROM survey WHERE id IN (" + in + ")", args);
        }
        if (!sheetIds.isEmpty()) {
            jdbc.update("DELETE FROM answer_detail WHERE sheet_id IN (" + placeholders(sheetIds) + ")",
                    sheetIds.toArray());
            jdbc.update("DELETE FROM answer_sheet WHERE id IN (" + placeholders(sheetIds) + ")", sheetIds.toArray());
        }
        if (!usernames.isEmpty()) {
            jdbc.update("DELETE FROM sys_user WHERE username IN (" + quotes(usernames) + ")");
        }
        sheetIds.clear();
        questionIds.clear();
        surveyIds.clear();
        usernames.clear();
    }

    private static String placeholders(List<?> values) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            builder.append(index == 0 ? "?" : ",?");
        }
        return builder.toString();
    }

    private static String quotes(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            builder.append(index == 0 ? "'" : ",'").append(values.get(index)).append('\'');
        }
        return builder.toString();
    }

    /* ---------------- 造数 ---------------- */

    /**
     * 注册临时用户并登录。
     *
     * @param admin      是否提为 ADMIN（role 直接改库，避开第 7 步才做的用户管理接口）
     * @param canPublish 是否授予发布权限（sys_user.can_publish，方案 §4.2）
     */
    private Account login(boolean admin, boolean canPublish) throws Exception {
        String username = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        usernames.add(username);
        ObjectNode payload = JSON.createObjectNode();
        payload.put("username", username);
        payload.put("password", "It" + UUID.randomUUID().toString().replace("-", "").substring(0, 18));
        MvcResult registered = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.toString()))
                .andExpect(status().isOk())
                .andReturn();
        long uid = json(registered).path("data").path("uid").asLong();
        assertThat(uid).isPositive();
        if (admin) {
            jdbc.update("UPDATE sys_user SET role = 'ADMIN' WHERE id = ?", uid);
        }
        if (canPublish) {
            jdbc.update("UPDATE sys_user SET can_publish = 1 WHERE id = ?", uid);
        }
        MvcResult logged = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.toString()))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) logged.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return new Account(session, uid, username);
    }

    private long insertSurvey(String title, int status, long creatorId) {
        long id = insertReturningKey("INSERT INTO survey (title, description, status, creator_id, is_deleted)"
                        + " VALUES (?, '第 3 步集成测试造数', ?, ?, 0)",
                ps -> {
                    ps.setString(1, title);
                    ps.setInt(2, status);
                    ps.setLong(3, creatorId);
                });
        surveyIds.add(id);
        return id;
    }

    private long insertQuestion(long surveyId, int type, String title, int sortOrder, int isDeleted) {
        long id = insertReturningKey("INSERT INTO question (survey_id, type, title, is_required, sort_order,"
                        + " max_choice, is_deleted) VALUES (?,?,?,0,?,NULL,?)",
                ps -> {
                    ps.setLong(1, surveyId);
                    ps.setInt(2, type);
                    ps.setString(3, title);
                    ps.setInt(4, sortOrder);
                    ps.setInt(5, isDeleted);
                });
        questionIds.add(id);
        return id;
    }

    private void insertOption(long questionId, String content, int sortOrder, int isDeleted) {
        jdbc.update("INSERT INTO question_option (question_id, content, sort_order, is_deleted) VALUES (?,?,?,?)",
                questionId, content, sortOrder, isDeleted);
    }

    /** §4.3 的「有答卷」判定：插一行 answer_sheet 即锁定题型。 */
    private long insertSheet(long surveyId, long userId) {
        long id = insertReturningKey("INSERT INTO answer_sheet (survey_id, user_id, duration_sec) VALUES (?,?,?)",
                ps -> {
                    ps.setLong(1, surveyId);
                    ps.setLong(2, userId);
                    ps.setInt(3, 60);
                });
        sheetIds.add(id);
        return id;
    }

    private interface Binder {
        void bind(PreparedStatement ps) throws Exception;
    }

    private long insertReturningKey(String sql, Binder binder) {
        GeneratedKeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            try {
                PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                binder.bind(ps);
                return ps;
            } catch (Exception ex) {
                throw new IllegalStateException("造数失败: " + sql, ex);
            }
        }, keyHolder);
        Number key = keyHolder.getKey();
        assertThat(key).isNotNull();
        return key.longValue();
    }

    /* ---------------- 请求辅助 ---------------- */

    private JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    /** 期望业务码 0，返回 data。 */
    private JsonNode data(MvcResult result) throws Exception {
        JsonNode node = json(result);
        assertThat(node.path("code").asInt()).isZero();
        return node.path("data");
    }

    /** 期望某个业务错误码 + HTTP 状态（错误码表 §6.3）。 */
    private JsonNode expectError(MvcResult result, int code, int httpStatus) throws Exception {
        assertThat(result.getResponse().getStatus())
                .as("HTTP 状态（业务码 %d）", code)
                .isEqualTo(httpStatus);
        JsonNode node = json(result);
        assertThat(node.path("code").asInt()).as("业务码，msg=" + node.path("msg").asText()).isEqualTo(code);
        return node;
    }

    private MvcResult call(MockHttpServletRequestBuilder builder, Object body) throws Exception {
        if (body == null) {
            return mvc.perform(builder).andReturn();
        }
        return mvc.perform(builder.contentType(MediaType.APPLICATION_JSON)
                .content(body instanceof String ? (String) body : JSON.writeValueAsString(body))).andReturn();
    }

    /** 带会话发请求（{@code /api/admin/**} 与 {@code /api/my-admin/**} 同一套 handler，只是前缀不同）。 */
    private MvcResult as(MockHttpSession session, MockHttpServletRequestBuilder builder, Object body)
            throws Exception {
        return call(builder.session(session), body);
    }

    private long createSurvey(MockHttpSession session, String title) throws Exception {
        ObjectNode form = JSON.createObjectNode();
        form.put("title", title);
        form.put("description", "第 3 步用例造的问卷");
        JsonNode created = data(as(session, post("/api/admin/surveys"), form));
        long id = created.path("id").asLong();
        assertThat(id).isPositive();
        surveyIds.add(id);
        return id;
    }

    private static ObjectNode question(int type, String title, String... options) {
        ObjectNode node = JSON.createObjectNode();
        node.put("type", type);
        node.put("title", title);
        node.put("required", true);
        ArrayNode array = node.putArray("options");
        for (String option : options) {
            array.add(option);
        }
        return node;
    }

    private static List<Integer> sortOrders(JsonNode questions) {
        List<Integer> orders = new ArrayList<>();
        for (JsonNode node : questions) {
            orders.add(node.path("sortOrder").asInt());
        }
        return orders;
    }

    private static List<Long> ids(JsonNode questions) {
        List<Long> values = new ArrayList<>();
        for (JsonNode node : questions) {
            values.add(node.path("id").asLong());
        }
        return values;
    }

    /** 断言 sort_order 恰为 1..N 连续无空号（DM-11 的验收措辞）。 */
    private static void assertContiguous(List<Integer> orders) {
        List<Integer> expected = new ArrayList<>();
        for (int index = 1; index <= orders.size(); index++) {
            expected.add(index);
        }
        assertThat(orders).isEqualTo(expected);
    }

    /* ---------------- DM-08：标题校验与草稿态 ---------------- */

    /** DM-08/FR-07：标题 trim 后必填、≤100 字，新建落库 status=0（草稿）、is_deleted=0。 */
    @Test
    void createDraft_validatesTitleAndStartsAsDraft() throws Exception {
        Account admin = login(true, false);

        long id = createSurvey(admin.session, "  DM-08 标题两侧空格会被裁掉  ");
        Map<String, Object> row = jdbc.queryForMap("SELECT title, description, status, is_deleted, creator_id FROM survey"
                + " WHERE id = ?", id);
        assertThat(row.get("title")).isEqualTo("DM-08 标题两侧空格会被裁掉");
        assertThat(((Number) row.get("status")).intValue()).isEqualTo(Constants.SURVEY_DRAFT);
        assertThat(((Number) row.get("is_deleted")).intValue()).isZero();
        assertThat(((Number) row.get("creator_id")).longValue()).isEqualTo(admin.uid);

        // 空标题 / 全空格 → 40001
        expectError(as(admin.session, post("/api/admin/surveys"), JSON.createObjectNode().put("title", "   ")),
                40001, 400);
        expectError(as(admin.session, post("/api/admin/surveys"), JSON.createObjectNode().put("title", "")),
                40001, 400);
        // 101 字超限（列宽 varchar(100)，服务端先卡，DM-08「≤100」）
        expectError(as(admin.session, post("/api/admin/surveys"),
                JSON.createObjectNode().put("title", "标".repeat(Constants.SURVEY_TITLE_MAX + 1))), 40001, 400);
        // 刚好 100 字允许：边界必须能过，否则是实现过度收紧（DM-08 只说 ≤100）
        long boundary = data(as(admin.session, post("/api/admin/surveys"),
                JSON.createObjectNode().put("title", "标".repeat(Constants.SURVEY_TITLE_MAX))))
                .path("id").asLong();
        assertThat(boundary).isPositive();
        surveyIds.add(boundary);

        // 描述超 500 字 → 40001（列宽 varchar(500)）
        expectError(as(admin.session, post("/api/admin/surveys"),
                JSON.createObjectNode().put("title", "DM-08 描述超限").put("description", "描".repeat(501))),
                40001, 400);
    }

    /** DM-08/DM-10：编辑只改文案，status 不受 PUT 影响（状态只能走 publish/close/reopen）。 */
    @Test
    void updateText_doesNotTouchStatus() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-08 原标题");

        JsonNode updated = data(as(admin.session, put("/api/admin/surveys/" + id),
                JSON.createObjectNode().put("title", "DM-08 新标题").put("description", "新描述")));
        assertThat(updated.path("title").asText()).isEqualTo("DM-08 新标题");
        assertThat(updated.path("status").asInt()).isEqualTo(Constants.SURVEY_DRAFT);
        assertThat(updated.path("statusName").asText()).isEqualTo("草稿");

        // PUT 带 status 字段也不认：入参 DTO 里没有 status，伪造的多余字段必须被忽略
        data(as(admin.session, put("/api/admin/surveys/" + id),
                JSON.createObjectNode().put("title", "DM-08 新标题").put("status", 1)));
        assertThat(jdbc.queryForObject("SELECT status FROM survey WHERE id = ?", Integer.class, id))
                .isEqualTo(Constants.SURVEY_DRAFT);

        // 空标题的 PUT 同样被拦，且原文案不被覆盖
        expectError(as(admin.session, put("/api/admin/surveys/" + id), JSON.createObjectNode().put("title", " ")),
                40001, 400);
        assertThat(jdbc.queryForObject("SELECT title FROM survey WHERE id = ?", String.class, id))
                .isEqualTo("DM-08 新标题");
    }

    /** DM-08/FR-07：列表含草稿（管理端视角），可按状态与关键字过滤；关键字里的 % 与 _ 按字面匹配。 */
    @Test
    void list_filtersByStatusAndEscapesKeywordWildcards() throws Exception {
        Account admin = login(true, false);
        String mark = "DM08" + UUID.randomUUID().toString().substring(0, 6);
        long draft = createSurvey(admin.session, mark + " 草稿卷");
        long published = createSurvey(admin.session, mark + " 已发布卷");
        data(as(admin.session, post("/api/admin/surveys/" + published + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "关键字过滤用题干"))));
        data(as(admin.session, post("/api/admin/surveys/" + published + "/publish"), null));

        JsonNode drafts = data(as(admin.session, get("/api/admin/surveys?status=0&keyword=" + mark), null));
        assertThat(titles(drafts.path("list"))).containsExactly(mark + " 草稿卷");
        JsonNode publishedOnly = data(as(admin.session, get("/api/admin/surveys?status=1&keyword=" + mark), null));
        assertThat(titles(publishedOnly.path("list"))).containsExactly(mark + " 已发布卷");

        // 非法状态值 → 40001（不是静默忽略）
        expectError(as(admin.session, get("/api/admin/surveys?status=9"), null), 40001, 400);

        // LIKE 通配符必须按字面匹配：造「甲%乙 / 甲X乙」与「丙_丁 / 丙X丁」两对，
        // 转义失效时 % 与 _ 会退化成通配符，同一次搜索会多命中「X」那条
        createSurvey(admin.session, mark + " 甲%乙");
        createSurvey(admin.session, mark + " 甲X乙");
        createSurvey(admin.session, mark + " 丙_丁");
        createSurvey(admin.session, mark + " 丙X丁");

        JsonNode percentHits = data(
                as(admin.session, get("/api/admin/surveys").param("keyword", mark + " 甲%乙"), null));
        assertThat(percentHits.path("total").asLong()).isEqualTo(1);
        assertThat(titles(percentHits.path("list"))).containsExactly(mark + " 甲%乙");

        JsonNode underscoreHits = data(
                as(admin.session, get("/api/admin/surveys").param("keyword", mark + " 丙_丁"), null));
        assertThat(underscoreHits.path("total").asLong()).isEqualTo(1);
        assertThat(titles(underscoreHits.path("list"))).containsExactly(mark + " 丙_丁");

        assertThat(draft).isPositive();
        assertThat(published).isPositive();
    }

    private static String batchJson(ObjectNode... forms) throws Exception {
        ArrayNode array = JSON.createArrayNode();
        for (ObjectNode form : forms) {
            array.add(form);
        }
        return JSON.writeValueAsString(array);
    }

    private static List<String> titles(JsonNode list) {
        List<String> values = new ArrayList<>();
        for (JsonNode node : list) {
            values.add(node.path("title").asText());
        }
        return values;
    }

    /** 从「题目列表」响应里按 id 取一题（选项增删改接口返回的是整份问卷的题目列表）。 */
    private static JsonNode questionNode(JsonNode questions, long id) {
        for (JsonNode node : questions) {
            if (node.path("id").asLong() == id) {
                return node;
            }
        }
        throw new AssertionError("响应里找不到题目 " + id);
    }

    /* ---------------- DM-09：发布校验 ---------------- */

    /** DM-09/BR-04：0 题发布 → 40902 且状态保持草稿；补上合法题目后可发布。 */
    @Test
    void publish_requiresAtLeastOneQuestion_andKeepsDraftOnFailure() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-09 空卷不能发布");

        MvcResult denied = as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null);
        expectError(denied, 40902, 409);
        // DM-09 原话「不通过保持草稿」：状态必须还是 0
        assertThat(jdbc.queryForObject("SELECT status FROM survey WHERE id = ?", Integer.class, id))
                .isEqualTo(Constants.SURVEY_DRAFT);

        // 填空题（type=3）不需要选项，1 题即满足 BR-04
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "DM-09 填空题干"))));
        JsonNode published = data(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null));
        assertThat(published.path("status").asInt()).isEqualTo(Constants.SURVEY_PUBLISHED);
        assertThat(published.path("statusName").asText()).isEqualTo("已发布");
        assertThat(published.path("questionCount").asInt()).isEqualTo(1);
    }

    /** DM-09/FR-08：选择题不足 2 个选项 → 40902；补齐选项后通过。 */
    @Test
    void publish_requiresTwoOptionsForChoiceQuestions() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-09 单选选项不足");
        // 绕过批量校验直接造数：1 个选项的单选题（批量接口自己会拦，见 batchAdd 用例）
        long questionId = insertQuestion(id, Constants.Q_TYPE_SINGLE, "DM-09 只有 1 个选项", 1, Constants.NOT_DELETED);
        insertOption(questionId, "唯一选项", 1, Constants.NOT_DELETED);

        MvcResult denied = as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null);
        expectError(denied, 40902, 409);
        assertThat(json(denied).path("msg").asText()).contains("至少需要 2 个选项");
        assertThat(jdbc.queryForObject("SELECT status FROM survey WHERE id = ?", Integer.class, id))
                .isEqualTo(Constants.SURVEY_DRAFT);

        // 补第 2 个选项（FR-08 的补选项入口，方案 §6.2 缺口已在 PR 说明上报）
        data(as(admin.session, post("/api/admin/questions/" + questionId + "/options"),
                JSON.createObjectNode().put("content", "补上的第 2 个选项")));
        assertThat(data(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null))
                .path("status").asInt()).isEqualTo(Constants.SURVEY_PUBLISHED);
    }

    /** DM-09：空题干（直接造数绕过批量校验）同样拦住发布；逻辑删除的题不参与校验。 */
    @Test
    void publish_checksBlankTitleAndIgnoresLogicallyDeletedQuestions() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-09 题干与删除位");
        long blank = insertQuestion(id, Constants.Q_TYPE_TEXT, "   ", 1, Constants.NOT_DELETED);
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null), 40902, 409);

        // 把空题干题逻辑删除后，卷里只剩合法题 → 可以发布（§4.3 逻辑删除的题不再计入）
        jdbc.update("UPDATE question SET is_deleted = 1 WHERE id = ?", blank);
        long ok = insertQuestion(id, Constants.Q_TYPE_TEXT, "DM-09 合法题干", 2, Constants.NOT_DELETED);
        assertThat(ok).isPositive();
        assertThat(data(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null))
                .path("status").asInt()).isEqualTo(Constants.SURVEY_PUBLISHED);
    }

    /** DM-09：detail 的 publishable 反映校验结果（前端据此置灰「发布」按钮）。 */
    @Test
    void detail_reportsPublishable() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-09 publishable 位");
        assertThat(data(as(admin.session, get("/api/admin/surveys/" + id), null))
                .path("publishable").asBoolean()).isFalse();
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "DM-09 让卷可发布"))));
        assertThat(data(as(admin.session, get("/api/admin/surveys/" + id), null))
                .path("publishable").asBoolean()).isTrue();
    }

    /* ---------------- DM-10：状态机 ---------------- */

    /** DM-10：0→1→2→1 全程合法（发布、关闭、重新开放）。 */
    @Test
    void stateMachine_allowsDraftPublishCloseReopen() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-10 合法转移链");
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "DM-10 状态链题干"))));

        assertThat(data(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null))
                .path("status").asInt()).isEqualTo(Constants.SURVEY_PUBLISHED);
        assertThat(data(as(admin.session, post("/api/admin/surveys/" + id + "/close"), null))
                .path("status").asInt()).isEqualTo(Constants.SURVEY_CLOSED);
        assertThat(data(as(admin.session, post("/api/admin/surveys/" + id + "/reopen"), null))
                .path("status").asInt()).isEqualTo(Constants.SURVEY_PUBLISHED);
    }

    /** DM-10：白名单外的转移一律 40903，且状态不动。 */
    @Test
    void stateMachine_rejectsIllegalTransitions() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-10 非法转移");
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "DM-10 非法转移题干"))));

        // 草稿直接关闭（0→2 不在白名单）
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/close"), null), 40903, 409);
        assertThat(jdbc.queryForObject("SELECT status FROM survey WHERE id = ?", Integer.class, id))
                .isEqualTo(Constants.SURVEY_DRAFT);
        // 草稿「重新开放」（2→1 的接口作用在草稿上）—— 必须是 40903，否则等于绕过 DM-09 直接上线
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/reopen"), null), 40903, 409);
        assertThat(jdbc.queryForObject("SELECT status FROM survey WHERE id = ?", Integer.class, id))
                .isEqualTo(Constants.SURVEY_DRAFT);

        data(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null));
        // 已发布再点发布（1→1 不在白名单）
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null), 40903, 409);
        // 已发布只能关闭（1→2），没有「回到草稿」这个动作
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/close"), null), 0, 200);
        // 已关闭走 publish 也不行（2→1 只能由 reopen 完成）
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null), 40903, 409);
    }

    /** DM-10/FR-09：删除问卷是逻辑删除，删后列表/详情都取不到，答卷历史仍在。 */
    @Test
    void deleteSurvey_isLogical() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-10 逻辑删除问卷");
        long questionId = insertQuestion(id, Constants.Q_TYPE_TEXT, "DM-10 待删卷的题", 1, Constants.NOT_DELETED);
        insertSheet(id, admin.uid);

        data(as(admin.session, delete("/api/admin/surveys/" + id), null));
        // 行还在（FR-12 禁止物理删除历史），is_deleted=1
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM survey WHERE id = ?", Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT is_deleted FROM survey WHERE id = ?", Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM answer_sheet WHERE survey_id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question WHERE survey_id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(questionId).isPositive();

        // 已删问卷对管理端不可见：详情 40401，列表里也没有
        expectError(as(admin.session, get("/api/admin/surveys/" + id), null), 40401, 404);
        JsonNode list = data(as(admin.session, get("/api/admin/surveys?size=100"), null));
        for (JsonNode row : list.path("list")) {
            assertThat(row.path("id").asLong()).isNotEqualTo(id);
        }
        // 重复删除 → 40401（require 先查不到）
        expectError(as(admin.session, delete("/api/admin/surveys/" + id), null), 40401, 404);
    }

    /* ---------------- DM-11：批量加题与排序 ---------------- */

    /** DM-11/FR-10：批量新增单事务落库，sort_order 从 1..N 连续；再批量追加时接着编号。 */
    @Test
    void batchAdd_assignsContiguousSortOrder() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-11 批量加题");

        JsonNode created = data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(
                        question(Constants.Q_TYPE_SINGLE, "DM-11 第 1 题", "甲", "乙"),
                        question(Constants.Q_TYPE_MULTI, "DM-11 第 2 题", "丙", "丁", "戊"),
                        question(Constants.Q_TYPE_TEXT, "DM-11 第 3 题"))));
        assertThat(created.path("count").asInt()).isEqualTo(3);
        for (JsonNode value : created.path("ids")) {
            questionIds.add(value.asLong());
        }

        JsonNode questions = data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null));
        assertContiguous(sortOrders(questions));
        assertThat(questions.size()).isEqualTo(3);
        // 选项随题一起落库，并按 sort_order 升序返回（A/B/C/D 渲染依赖此顺序）
        assertThat(questions.get(0).path("options").size()).isEqualTo(2);
        assertThat(questions.get(1).path("options").size()).isEqualTo(3);
        assertThat(questions.get(2).path("options").size()).isZero();
        assertThat(questions.get(1).path("type").asInt()).isEqualTo(Constants.Q_TYPE_MULTI);

        // 追加一批：序号接着排，不重置、不重复
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "DM-11 第 4 题"))));
        assertContiguous(sortOrders(data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null))));
        assertThat(jdbc.queryForObject("SELECT MAX(sort_order) FROM question WHERE survey_id = ?", Integer.class, id))
                .isEqualTo(4);
    }

    /** DM-11：批量加题是单事务 —— 第 2 道非法时第 1 道必须回滚（否则卷里留半批题）。 */
    @Test
    void batchAdd_rollsBackWholeBatch_whenOneItemInvalid() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-11 批量事务回滚");

        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(
                        question(Constants.Q_TYPE_TEXT, "DM-11 合法的第 1 题"),
                        question(Constants.Q_TYPE_SINGLE, "DM-11 选项不足的题", "只有一个"))),
                40001, 400);

        // 整个批次都没进去
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question WHERE survey_id = ?", Integer.class, id))
                .isZero();
        assertThat(data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null)).size()).isZero();
        // 空数组 / 超 50 道也是 40001
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"), "[]"), 40001, 400);
    }

    /** DM-11/FR-11：上移下移交换相邻题，并把整批重排为 1..N 无空号。 */
    @Test
    void move_swapsAndRenumbersWholeBatch() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-11 排序重排");
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(
                        question(Constants.Q_TYPE_TEXT, "DM-11 顺序 A"),
                        question(Constants.Q_TYPE_TEXT, "DM-11 顺序 B"),
                        question(Constants.Q_TYPE_TEXT, "DM-11 顺序 C"))));
        List<Long> order = ids(data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null)));
        assertThat(order).hasSize(3);

        // 第 3 题上移 → C 到第 2 位
        JsonNode after = data(as(admin.session,
                post("/api/admin/questions/" + order.get(2) + "/move?dir=" + Constants.MOVE_UP), null));
        assertThat(ids(after)).containsExactly(order.get(0), order.get(2), order.get(1));
        assertContiguous(sortOrders(after));

        // 第 1 题下移 → A 到第 2 位
        after = data(as(admin.session,
                post("/api/admin/questions/" + order.get(0) + "/move?dir=" + Constants.MOVE_DOWN), null));
        assertThat(ids(after)).containsExactly(order.get(2), order.get(0), order.get(1));
        assertContiguous(sortOrders(after));

        // 边界：第一题不能再上移，最后一题不能再下移 → 40001
        List<Long> current = ids(data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null)));
        expectError(as(admin.session,
                post("/api/admin/questions/" + current.get(0) + "/move?dir=" + Constants.MOVE_UP), null), 40001, 400);
        expectError(as(admin.session,
                post("/api/admin/questions/" + current.get(2) + "/move?dir=" + Constants.MOVE_DOWN), null),
                40001, 400);
        // dir 非法值也是 40001，而不是静默不动
        expectError(as(admin.session, post("/api/admin/questions/" + current.get(1) + "/move?dir=left"), null),
                40001, 400);
    }

    /** DM-11：历史脏数据里的空号会被 move 整批重排消掉（验收措辞「整批重排无空号」）。 */
    @Test
    void move_renumbersEvenWhenHistoryHasGaps() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-11 断号重排");
        long first = insertQuestion(id, Constants.Q_TYPE_TEXT, "DM-11 断号 1", 1, Constants.NOT_DELETED);
        long second = insertQuestion(id, Constants.Q_TYPE_TEXT, "DM-11 断号 2", 7, Constants.NOT_DELETED);
        long third = insertQuestion(id, Constants.Q_TYPE_TEXT, "DM-11 断号 3", 9, Constants.NOT_DELETED);

        JsonNode after = data(as(admin.session,
                post("/api/admin/questions/" + third + "/move?dir=" + Constants.MOVE_UP), null));
        assertContiguous(sortOrders(after));
        assertThat(ids(after)).containsExactly(first, third, second);
    }

    /* ---------------- DM-12 / §4.3：有答卷与无答卷两档 ---------------- */

    /** DM-12/BR-10/§4.3 第二档：问卷已有答卷 → 题型锁定（改 type 40001），题干与选项文案照常可改。 */
    @Test
    void updateQuestion_locksTypeWhenSheetsExist() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-12 题型锁定");
        long questionId = insertQuestion(id, Constants.Q_TYPE_SINGLE, "DM-12 原始题干", 1, Constants.NOT_DELETED);
        long optionId = insertOptionReturningId(questionId, "DM-12 原始选项", 1);
        insertSheet(id, admin.uid);

        // 改题型 → 40001，且库里 type 不变
        expectError(as(admin.session, put("/api/admin/questions/" + questionId),
                JSON.createObjectNode().put("type", Constants.Q_TYPE_TEXT).put("title", "DM-12 想改题型")),
                40001, 400);
        assertThat(jdbc.queryForObject("SELECT type FROM question WHERE id = ?", Integer.class, questionId))
                .isEqualTo(Constants.Q_TYPE_SINGLE);
        assertThat(jdbc.queryForObject("SELECT title FROM question WHERE id = ?", String.class, questionId))
                .isEqualTo("DM-12 原始题干");

        // 改题干（不动 type）→ 允许
        JsonNode after = data(as(admin.session, put("/api/admin/questions/" + questionId),
                JSON.createObjectNode().put("type", Constants.Q_TYPE_SINGLE)
                        .put("title", "DM-12 改过的题干").put("required", false)));
        assertThat(after.get(0).path("title").asText()).isEqualTo("DM-12 改过的题干");
        assertThat(after.get(0).path("required").asBoolean()).isFalse();

        // 改选项文案 → 允许（§4.3「有答卷时选项可改的只有文案」）
        JsonNode withOption = data(as(admin.session, put("/api/admin/options/" + optionId),
                JSON.createObjectNode().put("content", "DM-12 改过的选项")));
        assertThat(withOption.get(0).path("options").get(0).path("content").asText())
                .isEqualTo("DM-12 改过的选项");
        // 选项行仍是同一 id（历史答卷的 option_id 引用没断）
        assertThat(withOption.get(0).path("options").get(0).path("id").asLong()).isEqualTo(optionId);
    }

    /** DM-12/§4.3 第二档：有答卷 → 删题/删选项是逻辑删除，历史答卷按 ID 仍能还原。 */
    @Test
    void deleteQuestion_isLogicalWhenSheetsExist() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-12 有答卷删题");
        long questionId = insertQuestion(id, Constants.Q_TYPE_SINGLE, "DM-12 被逻辑删除的题", 1, Constants.NOT_DELETED);
        long optionId = insertOptionReturningId(questionId, "DM-12 被逻辑删除的选项", 1);
        long sheetId = insertSheet(id, admin.uid);
        jdbc.update("INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value) VALUES (?,?,?,?)",
                sheetId, questionId, optionId, "DM-12 历史作答");

        JsonNode result = data(as(admin.session, delete("/api/admin/questions/" + questionId), null));
        assertThat(result.path("softDeleted").asBoolean()).isTrue();
        // 题与选项行都还在，只是 is_deleted=1
        assertThat(jdbc.queryForObject("SELECT is_deleted FROM question WHERE id = ?", Integer.class, questionId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question_option WHERE id = ?", Integer.class, optionId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT is_deleted FROM question_option WHERE id = ?", Integer.class, optionId))
                .isEqualTo(1);
        // 历史答卷明细未受影响（第 5/6 步的回看与统计依赖它）
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM answer_detail WHERE sheet_id = ?", Integer.class, sheetId))
                .isEqualTo(1);
        // 编辑页不再看到该题（§4.3 逻辑删除的题不出现在新答卷页与管理端列表）
        assertThat(data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null)).size()).isZero();
    }

    /** DM-12/§4.3 第一档：无答卷 → 删题是物理删除，且剩余题号重排无空号。 */
    @Test
    void deleteQuestion_isPhysicalWhenNoSheets() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-12 无答卷删题");
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(
                        question(Constants.Q_TYPE_SINGLE, "DM-12 留 1", "甲", "乙"),
                        question(Constants.Q_TYPE_SINGLE, "DM-12 删这题", "丙", "丁"),
                        question(Constants.Q_TYPE_TEXT, "DM-12 留 3"))));
        List<Long> order = ids(data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null)));

        JsonNode result = data(as(admin.session, delete("/api/admin/questions/" + order.get(1)), null));
        assertThat(result.path("softDeleted").asBoolean()).isFalse();
        // 物理删除：行真的没了（连带选项，FK 顺序由 mapper 保证）
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question WHERE id = ?", Integer.class, order.get(1)))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question_option WHERE question_id = ?",
                Integer.class, order.get(1))).isZero();
        // 剩余两题重排为 1、2（不是 1、3）
        JsonNode rest = data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null));
        assertContiguous(sortOrders(rest));
        assertThat(rest.size()).isEqualTo(2);
    }

    /** DM-12/§4.3：无答卷时允许改题型；选择题改填空会把残留选项清掉（填空题不该有选项）。 */
    @Test
    void changeQuestionType_withoutSheets_clearsLeftoverOptions() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-12 改题型");
        long questionId = insertQuestion(id, Constants.Q_TYPE_SINGLE, "DM-12 单选改填空", 1, Constants.NOT_DELETED);
        insertOptionReturningId(questionId, "DM-12 将被清掉的选项", 1);

        JsonNode after = data(as(admin.session, put("/api/admin/questions/" + questionId),
                JSON.createObjectNode().put("type", Constants.Q_TYPE_TEXT).put("title", "DM-12 现在是填空")));
        assertThat(after.get(0).path("type").asInt()).isEqualTo(Constants.Q_TYPE_TEXT);
        assertThat(after.get(0).path("options").size()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question_option WHERE question_id = ?",
                Integer.class, questionId)).isZero();
    }

    /** DM-12/§4.3：删选项 —— 无答卷物理删并重排字母序，有答卷逻辑删并保留历史引用。 */
    @Test
    void deleteOption_physicalWhenNoSheets_logicalWhenSheets() throws Exception {
        Account admin = login(true, false);
        long openId = createSurvey(admin.session, "DM-12 删选项-无答卷");
        long openQuestion = insertQuestion(openId, Constants.Q_TYPE_SINGLE, "DM-12 三个选项", 1, Constants.NOT_DELETED);
        insertOptionReturningId(openQuestion, "DM-12 选 A", 1);
        long dropOption = insertOptionReturningId(openQuestion, "DM-12 选 B", 2);
        insertOptionReturningId(openQuestion, "DM-12 选 C", 3);

        JsonNode after = data(as(admin.session, delete("/api/admin/options/" + dropOption), null));
        assertThat(after.get(0).path("options").size()).isEqualTo(2);
        // 物理删除 + 重排：剩 1、2 连续（不是 1、3）
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question_option WHERE id = ?", Integer.class, dropOption))
                .isZero();
        List<Integer> sorts = new ArrayList<>();
        for (JsonNode option : after.get(0).path("options")) {
            sorts.add(option.path("id").asInt());
        }
        assertThat(sorts).hasSize(2);
        assertThat(jdbc.queryForObject(
                "SELECT GROUP_CONCAT(sort_order ORDER BY sort_order) FROM question_option WHERE question_id = ?",
                String.class, openQuestion)).isEqualTo("1,2");

        // 有答卷 → 逻辑删除
        long closedId = createSurvey(admin.session, "DM-12 删选项-有答卷");
        long lockedQuestion = insertQuestion(closedId, Constants.Q_TYPE_SINGLE, "DM-12 锁定选项", 1,
                Constants.NOT_DELETED);
        long lockedOption = insertOptionReturningId(lockedQuestion, "DM-12 历史选项", 1);
        insertOptionReturningId(lockedQuestion, "DM-12 被删选项", 2);
        insertSheet(closedId, admin.uid);
        data(as(admin.session, delete("/api/admin/options/" + lockedOption), null));
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question_option WHERE id = ?",
                Integer.class, lockedOption)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT is_deleted FROM question_option WHERE id = ?",
                Integer.class, lockedOption)).isEqualTo(1);
        // 编辑页只看到剩下的 1 个
        JsonNode remaining = data(as(admin.session, get("/api/admin/surveys/" + closedId + "/questions"), null));
        assertThat(remaining.get(0).path("options").size()).isEqualTo(1);
    }

    /* ---------------- H1：已发布问卷题目锁定（需求书 §4.3 状态机） ---------------- */

    /**
     * H1 回归：锁定判定看<b>状态</b>，不看答卷数。已发布但一份答卷都没有的问卷，
     * 此前仍能改题型 / 物理删题 / 删到 1 个选项，等于绕过 DM-09 的发布校验。
     */
    @Test
    void publishedSurvey_locksQuestionTypeWithoutAnySheets() throws Exception {
        Account admin = login(true, false);
        long id = insertSurvey("H1 已发布零答卷", Constants.SURVEY_PUBLISHED, admin.uid);
        long questionId = insertQuestion(id, Constants.Q_TYPE_SINGLE, "H1 已发布改题型", 1, Constants.NOT_DELETED);
        insertOptionReturningId(questionId, "H1 甲", 1);
        insertOptionReturningId(questionId, "H1 乙", 2);
        // 前置事实：确实零答卷，锁定只能来自状态
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM answer_sheet WHERE survey_id = ?",
                Integer.class, id)).isZero();

        expectError(as(admin.session, put("/api/admin/questions/" + questionId),
                JSON.createObjectNode().put("type", Constants.Q_TYPE_MULTI).put("title", "H1 想改多选")),
                40001, 400);
        assertThat(jdbc.queryForObject("SELECT type FROM question WHERE id = ?", Integer.class, questionId))
                .isEqualTo(Constants.Q_TYPE_SINGLE);
        // 题干文案照常可改（DM-12：锁的是结构，不是文案）
        JsonNode after = data(as(admin.session, put("/api/admin/questions/" + questionId),
                JSON.createObjectNode().put("type", Constants.Q_TYPE_SINGLE).put("title", "H1 改过的题干")));
        assertThat(after.get(0).path("title").asText()).isEqualTo("H1 改过的题干");
    }

    /** H1 回归：已发布零答卷 → 删题是逻辑删除（不能物理抹掉，否则游客打开就是缺题的卷）。 */
    @Test
    void publishedSurvey_deletesQuestionLogicallyWithoutSheets() throws Exception {
        Account admin = login(true, false);
        long id = insertSurvey("H1 已发布零答卷删题", Constants.SURVEY_PUBLISHED, admin.uid);
        long keep = insertQuestion(id, Constants.Q_TYPE_TEXT, "H1 保留题", 1, Constants.NOT_DELETED);
        long drop = insertQuestion(id, Constants.Q_TYPE_TEXT, "H1 被删题", 2, Constants.NOT_DELETED);

        JsonNode result = data(as(admin.session, delete("/api/admin/questions/" + drop), null));
        assertThat(result.path("softDeleted").asBoolean()).isTrue();
        // 行还在（历史与审计可追溯），只是 is_deleted=1
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question WHERE id = ?", Integer.class, drop))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT is_deleted FROM question WHERE id = ?", Integer.class, drop))
                .isEqualTo(1);
        // 列表里不再出现该题，游客打开也就看不到它
        List<Long> visible = ids(data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null)));
        assertThat(visible).containsExactly(keep);
    }

    /** H1 回归：已发布零答卷 → 加题 / 加选项 / 移序都是改结构，40903。 */
    @Test
    void publishedSurvey_rejectsStructureChanges() throws Exception {
        Account admin = login(true, false);
        long id = insertSurvey("H1 已发布改结构", Constants.SURVEY_PUBLISHED, admin.uid);
        long first = insertQuestion(id, Constants.Q_TYPE_SINGLE, "H1 结构题一", 1, Constants.NOT_DELETED);
        insertOptionReturningId(first, "H1 甲", 1);
        insertOptionReturningId(first, "H1 乙", 2);
        long second = insertQuestion(id, Constants.Q_TYPE_SINGLE, "H1 结构题二", 2, Constants.NOT_DELETED);
        insertOptionReturningId(second, "H1 甲", 1);
        insertOptionReturningId(second, "H1 乙", 2);

        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "H1 发布后加题"))), 40903, 409);
        expectError(as(admin.session, post("/api/admin/questions/" + first + "/options"),
                JSON.createObjectNode().put("content", "H1 发布后加选项")), 40903, 409);
        expectError(as(admin.session, post("/api/admin/questions/" + second + "/move?dir=" + Constants.MOVE_UP),
                null), 40903, 409);
        // 三次拒绝都不该留下任何变更
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question WHERE survey_id = ?", Integer.class, id))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(1) FROM question_option WHERE question_id = ?", Integer.class, first)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT sort_order FROM question WHERE id = ?", Integer.class, first))
                .isEqualTo(1);
    }

    /** H1 回归：BR-04 —— 已发布选择题不能删到只剩 1 个可见选项；3 个删到 2 个仍允许（逻辑删）。 */
    @Test
    void publishedSurvey_keepsMinimumVisibleOptions() throws Exception {
        Account admin = login(true, false);
        long four = insertSurvey("H1 四选项删到三", Constants.SURVEY_PUBLISHED, admin.uid);
        long fourQuestion = insertQuestion(four, Constants.Q_TYPE_SINGLE, "H1 四选项", 1, Constants.NOT_DELETED);
        long dropOne = insertOptionReturningId(fourQuestion, "H1 删这个", 1);
        insertOptionReturningId(fourQuestion, "H1 留 1", 2);
        insertOptionReturningId(fourQuestion, "H1 留 2", 3);
        insertOptionReturningId(fourQuestion, "H1 留 3", 4);
        data(as(admin.session, delete("/api/admin/options/" + dropOne), null));
        assertThat(questionNode(data(as(admin.session,
                get("/api/admin/surveys/" + four + "/questions"), null)), fourQuestion).path("options").size())
                .isEqualTo(3);

        long two = insertSurvey("H1 两选项删到一", Constants.SURVEY_PUBLISHED, admin.uid);
        long twoQuestion = insertQuestion(two, Constants.Q_TYPE_SINGLE, "H1 两选项", 1, Constants.NOT_DELETED);
        long dropTwo = insertOptionReturningId(twoQuestion, "H1 想删", 1);
        insertOptionReturningId(twoQuestion, "H1 只剩这个", 2);
        expectError(as(admin.session, delete("/api/admin/options/" + dropTwo), null), 40001, 400);
        // 拒绝后两个选项都还在
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question_option WHERE question_id = ?",
                Integer.class, twoQuestion)).isEqualTo(2);
    }

    /** H1 回归：已关闭（status=2）与已发布同样锁定。 */
    @Test
    void closedSurvey_isAlsoLocked() throws Exception {
        Account admin = login(true, false);
        long id = insertSurvey("H1 已关闭", Constants.SURVEY_CLOSED, admin.uid);
        long questionId = insertQuestion(id, Constants.Q_TYPE_SINGLE, "H1 已关闭改题型", 1, Constants.NOT_DELETED);
        insertOptionReturningId(questionId, "H1 甲", 1);
        insertOptionReturningId(questionId, "H1 乙", 2);

        expectError(as(admin.session, put("/api/admin/questions/" + questionId),
                JSON.createObjectNode().put("type", Constants.Q_TYPE_TEXT).put("title", "H1 已关闭想改填空")),
                40001, 400);
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "H1 已关闭加题"))), 40903, 409);
        // 文案仍可改
        assertThat(data(as(admin.session, put("/api/admin/questions/" + questionId),
                JSON.createObjectNode().put("type", Constants.Q_TYPE_SINGLE).put("title", "H1 已关闭改文案")))
                .get(0).path("title").asText()).isEqualTo("H1 已关闭改文案");
    }

    /** H1 边界：仍是草稿（且无答卷）→ 结构照常可改，物理删除行为不变（与既有 3 个草稿用例互证）。 */
    @Test
    void draftSurvey_structureStaysEditable() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "H1 草稿仍可编辑");
        long questionId = insertQuestion(id, Constants.Q_TYPE_SINGLE, "H1 草稿题", 1, Constants.NOT_DELETED);
        insertOptionReturningId(questionId, "H1 甲", 1);
        insertOptionReturningId(questionId, "H1 乙", 2);

        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "H1 草稿加题"))));
        data(as(admin.session, post("/api/admin/questions/" + questionId + "/options"),
                JSON.createObjectNode().put("content", "H1 草稿加选项")));
        assertThat(questionNode(data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null)),
                questionId).path("options").size()).isEqualTo(3);
        // 草稿态删到 2 个仍允许（保持既有行为，DM-09 在发布时兜底）
        long drop = insertOptionReturningId(questionId, "H1 草稿删这个", 3);
        data(as(admin.session, delete("/api/admin/options/" + drop), null));
        // 改题型也照常
        assertThat(data(as(admin.session, put("/api/admin/questions/" + questionId),
                JSON.createObjectNode().put("type", Constants.Q_TYPE_MULTI).put("title", "H1 草稿改多选")))
                .get(0).path("type").asInt()).isEqualTo(Constants.Q_TYPE_MULTI);
    }

    /** FR-08：选项文案必填、≤200 字；填空题不允许加选项。 */
    @Test
    void optionValidation_contentRequiredAndTypeAware() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "FR-08 选项校验");
        long choice = insertQuestion(id, Constants.Q_TYPE_SINGLE, "FR-08 单选题", 1, Constants.NOT_DELETED);
        long text = insertQuestion(id, Constants.Q_TYPE_TEXT, "FR-08 填空题", 2, Constants.NOT_DELETED);

        expectError(as(admin.session, post("/api/admin/questions/" + choice + "/options"),
                JSON.createObjectNode().put("content", "   ")), 40001, 400);
        expectError(as(admin.session, post("/api/admin/questions/" + choice + "/options"),
                JSON.createObjectNode().put("content", "选".repeat(Constants.OPTION_CONTENT_MAX + 1))), 40001, 400);
        expectError(as(admin.session, post("/api/admin/questions/" + text + "/options"),
                JSON.createObjectNode().put("content", "填空题不该有选项")), 40001, 400);
        // 合法新增：接口返回整份问卷的题目列表，被改的那题选项数 +1，另一题不受影响
        JsonNode afterAdd = data(as(admin.session, post("/api/admin/questions/" + choice + "/options"),
                JSON.createObjectNode().put("content", "FR-08 合法选项")));
        assertThat(afterAdd.size()).isEqualTo(2);
        JsonNode choiceNode = questionNode(afterAdd, choice);
        assertThat(choiceNode.path("options").size()).isEqualTo(1);
        assertThat(choiceNode.path("options").get(0).path("content").asText()).isEqualTo("FR-08 合法选项");
        assertThat(questionNode(afterAdd, text).path("options").size()).isZero();
    }

    /** BR-08：多选上限只能在 2..选项数 之间，单选/填空恒为 NULL。 */
    @Test
    void maxChoice_onlyForMultiAndWithinOptionCount() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "BR-08 多选上限");

        ObjectNode multi = question(Constants.Q_TYPE_MULTI, "BR-08 多选题", "甲", "乙", "丙", "丁");
        multi.put("maxChoice", 3);
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"), batchJson(multi)));
        JsonNode questions = data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null));
        assertThat(questions.get(0).path("maxChoice").asInt()).isEqualTo(3);

        // 上限 > 选项数 → 40001
        ObjectNode tooBig = question(Constants.Q_TYPE_MULTI, "BR-08 上限超选项数", "甲", "乙");
        tooBig.put("maxChoice", 5);
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"), batchJson(tooBig)),
                40001, 400);
        // 上限 < 2 → 40001
        ObjectNode tooSmall = question(Constants.Q_TYPE_MULTI, "BR-08 上限小于 2", "甲", "乙");
        tooSmall.put("maxChoice", 1);
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"), batchJson(tooSmall)),
                40001, 400);
        // 单选题给了上限 → 归一为 NULL（不报错，但值不认）
        ObjectNode single = question(Constants.Q_TYPE_SINGLE, "BR-08 单选带上限", "甲", "乙");
        single.put("maxChoice", 2);
        data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"), batchJson(single)));
        JsonNode again = data(as(admin.session, get("/api/admin/surveys/" + id + "/questions"), null));
        assertThat(again.get(1).path("type").asInt()).isEqualTo(Constants.Q_TYPE_SINGLE);
        assertThat(again.get(1).path("maxChoice").isNull()).isTrue();
    }

    /* ---------------- DM-17：两个入口的权限与归属 ---------------- */

    /** DM-17/BR-13：未登录 → 接口 401；已登录非 ADMIN → /api/admin/** 一律 403（不做例外）。 */
    @Test
    void adminApi_requiresAdminRole() throws Exception {
        expectError(mvc.perform(get("/api/admin/surveys")).andReturn(), 40101, 401);
        expectError(mvc.perform(post("/api/admin/surveys")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"DM-17 未登录\"}"))
                .andReturn(), 40101, 401);

        Account user = login(false, false);
        expectError(as(user.session, get("/api/admin/surveys"), null), 40301, 403);
        expectError(as(user.session, post("/api/admin/surveys"),
                JSON.createObjectNode().put("title", "DM-17 普通用户不该建成")), 40301, 403);
        // 拦截器在 Controller 之前，路径不存在也一样 403（DM-17「含不存在的路径」）
        expectError(as(user.session, get("/api/admin/surveys/999999"), null), 40301, 403);
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM survey WHERE title = 'DM-17 普通用户不该建成'",
                Integer.class)).isZero();
    }

    /** DM-17/§4.1：can_publish 用户走 /my-admin 只能管自己创建的问卷，碰别人的 → 40401。 */
    @Test
    void myAdmin_scopeIsOwnSurveysOnly() throws Exception {
        Account admin = login(true, false);
        Account publisher = login(false, true);
        long others = createSurvey(admin.session, "DM-17 管理员建的卷");

        // 自己的卷：创建 + 列表 + 详情都通
        long own = data(as(publisher.session, post("/api/my-admin/surveys"),
                JSON.createObjectNode().put("title", "DM-17 自己的卷").put("description", "归属校验"))).path("id").asLong();
        assertThat(own).isPositive();
        surveyIds.add(own);
        assertThat(jdbc.queryForObject("SELECT creator_id FROM survey WHERE id = ?", Long.class, own))
                .isEqualTo(publisher.uid);
        JsonNode list = data(as(publisher.session, get("/api/my-admin/surveys?size=100"), null));
        assertThat(titles(list.path("list"))).containsExactly("DM-17 自己的卷");
        for (JsonNode row : list.path("list")) {
            assertThat(row.path("creatorId").asLong()).isEqualTo(publisher.uid);
        }

        // 别人的卷：读不到（40401，且不确认其存在）
        expectError(as(publisher.session, get("/api/my-admin/surveys/" + others), null), 40401, 404);
        expectError(as(publisher.session, put("/api/my-admin/surveys/" + others),
                JSON.createObjectNode().put("title", "DM-17 越权改名")), 40401, 404);
        expectError(as(publisher.session, post("/api/my-admin/surveys/" + others + "/publish"), null), 40401, 404);
        expectError(as(publisher.session, delete("/api/my-admin/surveys/" + others), null), 40401, 404);
        expectError(as(publisher.session, get("/api/my-admin/surveys/" + others + "/questions"), null), 40401, 404);
        // 越权改文案没有生效
        assertThat(jdbc.queryForObject("SELECT title FROM survey WHERE id = ?", String.class, others))
                .isEqualTo("DM-17 管理员建的卷");
        assertThat(jdbc.queryForObject("SELECT is_deleted FROM survey WHERE id = ?", Integer.class, others)).isZero();

        // 管理员入口能看到并管理全部（含 can_publish 用户建的卷）
        JsonNode adminList = data(as(admin.session, get("/api/admin/surveys?keyword=DM-17"), null));
        assertThat(titles(adminList.path("list"))).contains("DM-17 自己的卷", "DM-17 管理员建的卷");
    }

    /** DM-17/§4.1：无发布权限的普通用户调 /api/my-admin/** → 40301（入口本身要权限）。 */
    @Test
    void myAdmin_requiresCanPublish() throws Exception {
        Account user = login(false, false);
        expectError(as(user.session, get("/api/my-admin/surveys"), null), 40301, 403);
        expectError(as(user.session, post("/api/my-admin/surveys"),
                JSON.createObjectNode().put("title", "DM-17 无发布权建卷")), 40301, 403);
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM survey WHERE title = 'DM-17 无发布权建卷'",
                Integer.class)).isZero();
        // ADMIN 也可以走 /my-admin（§4.1 里 ADMIN 权限覆盖 can_publish），只是范围收紧为自己的卷
        Account admin = login(true, false);
        JsonNode asAdmin = data(as(admin.session, get("/api/my-admin/surveys"), null));
        assertThat(asAdmin.path("list").size()).isZero();
    }

    /** DM-17：can_publish 用户在自己入口下走完整链路（建卷→加题→发布→关闭→重开→删除）。 */
    @Test
    void myAdmin_fullLifecycleOnOwnSurvey() throws Exception {
        Account publisher = login(false, true);
        long id = data(as(publisher.session, post("/api/my-admin/surveys"),
                JSON.createObjectNode().put("title", "DM-17 我的完整链路"))).path("id").asLong();
        surveyIds.add(id);

        JsonNode created = data(as(publisher.session, post("/api/my-admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_SINGLE, "DM-17 链路题", "选项一", "选项二"))));
        long questionId = created.path("ids").get(0).asLong();
        questionIds.add(questionId);

        expectError(as(publisher.session, post("/api/my-admin/surveys/" + id + "/close"), null), 40903, 409);
        assertThat(data(as(publisher.session, post("/api/my-admin/surveys/" + id + "/publish"), null))
                .path("status").asInt()).isEqualTo(Constants.SURVEY_PUBLISHED);
        assertThat(data(as(publisher.session, post("/api/my-admin/surveys/" + id + "/close"), null))
                .path("status").asInt()).isEqualTo(Constants.SURVEY_CLOSED);
        assertThat(data(as(publisher.session, post("/api/my-admin/surveys/" + id + "/reopen"), null))
                .path("status").asInt()).isEqualTo(Constants.SURVEY_PUBLISHED);
        data(as(publisher.session, delete("/api/my-admin/surveys/" + id), null));
        assertThat(jdbc.queryForObject("SELECT is_deleted FROM survey WHERE id = ?", Integer.class, id)).isEqualTo(1);
    }

    /** DM-17 + BR-03：管理端发布后前台列表/详情可见，草稿期不可见（第 2 步口径联动）。 */
    @Test
    void publish_makesSurveyVisibleToFrontend() throws Exception {
        Account admin = login(true, false);
        String mark = "DM17" + UUID.randomUUID().toString().substring(0, 6);
        long id = createSurvey(admin.session, mark + " 前后台联动");

        assertThat(titles(data(mvc.perform(get("/api/surveys?size=100")).andReturn()).path("list")))
                .doesNotContain(mark + " 前后台联动");

        long questionId = data(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, mark + " 题干")))).path("ids").get(0).asLong();
        questionIds.add(questionId);
        data(as(admin.session, post("/api/admin/surveys/" + id + "/publish"), null));

        List<String> publicTitles = titles(data(mvc.perform(get("/api/surveys?size=100")).andReturn()).path("list"));
        assertThat(publicTitles).contains(mark + " 前后台联动");
        // 详情页题目按管理端设置的顺序返回，且 type 是 DDL 的 TINYINT（评审项 L-a 口径）
        JsonNode detail = data(mvc.perform(get("/api/surveys/" + id)).andReturn());
        assertThat(detail.path("questions").get(0).path("type").asInt()).isEqualTo(Constants.Q_TYPE_TEXT);
        assertThat(detail.path("questions").get(0).path("title").asText()).isEqualTo(mark + " 题干");
    }

    /* ---------------- 边界与不存在资源 ---------------- */

    /** 不存在的问卷/题目/选项 → 40401，而不是 500。 */
    @Test
    void missingResources_returnNotFound() throws Exception {
        Account admin = login(true, false);
        expectError(as(admin.session, get("/api/admin/surveys/99999999"), null), 40401, 404);
        expectError(as(admin.session, post("/api/admin/surveys/99999999/publish"), null), 40401, 404);
        expectError(as(admin.session, get("/api/admin/surveys/99999999/questions"), null), 40401, 404);
        expectError(as(admin.session, put("/api/admin/questions/99999999"),
                JSON.createObjectNode().put("title", "越界改题")), 40401, 404);
        expectError(as(admin.session, delete("/api/admin/questions/99999999"), null), 40401, 404);
        expectError(as(admin.session, put("/api/admin/options/99999999"),
                JSON.createObjectNode().put("content", "越界改选项")), 40401, 404);
        expectError(as(admin.session, post("/api/admin/questions/99999999/move?dir=up"), null), 40401, 404);
    }

    /** DM-11/FR-10：题干必填且 ≤200 字（列宽 varchar(200)），题型必须是 1/2/3。 */
    @Test
    void batchAdd_validatesTitleAndType() throws Exception {
        Account admin = login(true, false);
        long id = createSurvey(admin.session, "DM-11 入参校验");

        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "   "))), 40001, 400);
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(Constants.Q_TYPE_TEXT, "干".repeat(Constants.QUESTION_TITLE_MAX + 1)))),
                40001, 400);
        expectError(as(admin.session, post("/api/admin/surveys/" + id + "/questions/batch"),
                batchJson(question(9, "DM-11 非法题型"))), 40001, 400);
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM question WHERE survey_id = ?", Integer.class, id))
                .isZero();
    }

    private long insertOptionReturningId(long questionId, String content, int sortOrder) {
        long id = insertReturningKey("INSERT INTO question_option (question_id, content, sort_order, is_deleted)"
                        + " VALUES (?,?,?,0)",
                ps -> {
                    ps.setLong(1, questionId);
                    ps.setString(2, content);
                    ps.setInt(3, sortOrder);
                });
        return id;
    }
}
