package com.survey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.survey.common.Constants;
import com.survey.mapper.UserMapper;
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

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * DM-02 / DM-03 集成测试（方案 §9 第 2 步验收），连真实 MySQL（库 survey_system_test，§10）。
 *
 * <p>覆盖：BR-03 只呈现已发布未删除的问卷、分页 total、游客可浏览（§8.2a）、
 * 「已完成」标记与 sheetId（FR-02/FR-06）、题目与选项按 sort_order 升序（FR-03/DM-03）、
 * 题型按 DDL 的 TINYINT 1/2/3 透出（评审项 L-a）、草稿/不存在 → 40401，
 * 以及时区定案的实测断言（评审项 Z1）。
 *
 * <p>数据自造自清：每个用例插入带唯一标记的问卷，@AfterEach 按外键顺序删干净，不污染演示库既有 3 卷。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SurveyBrowseIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DateTimeFormatter SQL_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserMapper users;

    @Autowired
    private DataSource dataSource;

    private Long creatorId;
    private final List<Long> surveyIds = new ArrayList<>();
    private final List<Long> questionIds = new ArrayList<>();
    private final List<Long> sheetIds = new ArrayList<>();
    private final List<String> usernames = new ArrayList<>();

    /** 先确认连的是测试库（方案 §10：与主库隔离），否则断言全无意义。 */
    @BeforeEach
    void requireTestDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            assertThat(statement.executeQuery("SELECT COUNT(1) FROM sys_user").next()).isTrue();
            assertThat(connection.getCatalog()).isEqualTo("survey_system_test");
        }
        creatorId = jdbc.queryForObject("SELECT id FROM sys_user WHERE role = 'ADMIN' ORDER BY id LIMIT 1", Long.class);
        assertThat(creatorId).isNotNull();
    }

    @AfterEach
    void cleanup() {
        for (Long sheet : sheetIds) {
            jdbc.update("DELETE FROM answer_sheet WHERE id = ?", sheet);
        }
        if (!questionIds.isEmpty()) {
            jdbc.update("DELETE FROM question_option WHERE question_id IN (" + placeholders(questionIds) + ")",
                    questionIds.toArray());
        }
        for (Long question : questionIds) {
            jdbc.update("DELETE FROM question WHERE id = ?", question);
        }
        for (Long survey : surveyIds) {
            jdbc.update("DELETE FROM survey WHERE id = ?", survey);
        }
        for (String name : usernames) {
            users.deleteByUsername(name);
        }
        sheetIds.clear();
        questionIds.clear();
        surveyIds.clear();
        usernames.clear();
    }

    private static String placeholders(List<Long> ids) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < ids.size(); index++) {
            builder.append(index == 0 ? "?" : ",?");
        }
        return builder.toString();
    }

    /* ---------------- 造数 ---------------- */

    private long insertSurvey(String title, int status, int isDeleted) {
        String sql = "INSERT INTO survey (title, description, status, creator_id, is_deleted) VALUES (?,?,?,?,?)";
        long id = insertReturningKey(sql, ps -> {
            ps.setString(1, title);
            ps.setString(2, "集成测试造的问卷");
            ps.setInt(3, status);
            ps.setLong(4, creatorId);
            ps.setInt(5, isDeleted);
        });
        surveyIds.add(id);
        return id;
    }

    private long insertQuestion(long surveyId, int type, String title, int isRequired, int sortOrder, Integer maxChoice) {
        String sql = "INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice, is_deleted)"
                + " VALUES (?,?,?,?,?,?,0)";
        long id = insertReturningKey(sql, ps -> {
            ps.setLong(1, surveyId);
            ps.setInt(2, type);
            ps.setString(3, title);
            ps.setInt(4, isRequired);
            ps.setInt(5, sortOrder);
            if (maxChoice == null) {
                ps.setNull(6, java.sql.Types.INTEGER);
            } else {
                ps.setInt(6, maxChoice);
            }
        });
        questionIds.add(id);
        return id;
    }

    private void insertOption(long questionId, String content, int sortOrder, int isDeleted) {
        jdbc.update("INSERT INTO question_option (question_id, content, sort_order, is_deleted) VALUES (?,?,?,?)",
                questionId, content, sortOrder, isDeleted);
    }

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
                // PreparedStatementCreator 不允许抛受检异常，包一层便于定位造数失败原因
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

    private JsonNode body(MvcResult result) throws Exception {
        JsonNode node = json(result);
        assertThat(node.path("code").asInt()).isEqualTo(0);
        return node.path("data");
    }

    /** 注册一个临时用户并登录，返回会话（同时把 uid 记在数组里）。 */
    private MockHttpSession login(String role) throws Exception {
        String username = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        usernames.add(username);
        ObjectNode payload = JSON.createObjectNode();
        payload.put("username", username);
        payload.put("password", "It" + UUID.randomUUID().toString().replace("-", "").substring(0, 18));
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.toString()))
                .andExpect(status().isOk());
        if ("ADMIN".equals(role)) {
            jdbc.update("UPDATE sys_user SET role = 'ADMIN' WHERE username = ?", username);
        }
        MvcResult logged = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.toString()))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) logged.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private static List<String> titles(JsonNode list) {
        List<String> titles = new ArrayList<>();
        for (JsonNode node : list) {
            titles.add(node.path("title").asText());
        }
        return titles;
    }

    /* ---------------- DM-02：列表口径 ---------------- */

    /** BR-03/FR-02：列表只出现 status=1 且 is_deleted=0 的问卷；草稿、已关闭、已删除都不出现。 */
    @Test
    void listPublic_excludesDraftClosedDeleted() throws Exception {
        String mark = "BR-" + UUID.randomUUID().toString().substring(0, 8);
        long published = insertSurvey(mark + " 已发布", Constants.SURVEY_PUBLISHED, Constants.NOT_DELETED);
        insertSurvey(mark + " 草稿", Constants.SURVEY_DRAFT, Constants.NOT_DELETED);
        insertSurvey(mark + " 已关闭", Constants.SURVEY_CLOSED, Constants.NOT_DELETED);
        insertSurvey(mark + " 已删除", Constants.SURVEY_PUBLISHED, Constants.DELETED);

        JsonNode data = body(mvc.perform(get("/api/surveys?page=1&size=100")).andExpect(status().isOk()).andReturn());
        List<String> visible = titles(data.path("list"));
        assertThat(visible).contains(mark + " 已发布");
        assertThat(visible).doesNotContain(mark + " 草稿", mark + " 已关闭", mark + " 已删除");

        // total 必须等于库里「已发布未删除」的真实行数，而不是本页条数
        long expected = jdbc.queryForObject("SELECT COUNT(1) FROM survey WHERE status = 1 AND is_deleted = 0", Long.class);
        assertThat(data.path("total").asLong()).isEqualTo(expected);
        assertThat(data.path("list").size()).isEqualTo((int) expected);
        assertThat(data.path("page").asInt()).isEqualTo(1);
        assertThat(data.path("size").asInt()).isEqualTo(100);

        // 游客视角：submitted 恒 false、sheetId 为空（§8.2a）
        for (JsonNode row : data.path("list")) {
            if (row.path("id").asLong() == published) {
                assertThat(row.path("submitted").asBoolean()).isFalse();
                assertThat(row.path("sheetId").isNull()).isTrue();
            }
        }
    }

    /** FR-02：分页 —— size=1 时逐页取回不同问卷，total 不变。 */
    @Test
    void listPublic_pagesWithoutOverlap() throws Exception {
        String mark = "PG-" + UUID.randomUUID().toString().substring(0, 8);
        long first = insertSurvey(mark + " 一", Constants.SURVEY_PUBLISHED, Constants.NOT_DELETED);
        long second = insertSurvey(mark + " 二", Constants.SURVEY_PUBLISHED, Constants.NOT_DELETED);

        long total = jdbc.queryForObject("SELECT COUNT(1) FROM survey WHERE status = 1 AND is_deleted = 0", Long.class);
        assertThat(total).isGreaterThanOrEqualTo(2);

        JsonNode page1 = body(mvc.perform(get("/api/surveys?page=1&size=1")).andExpect(status().isOk()).andReturn());
        JsonNode page2 = body(mvc.perform(get("/api/surveys?page=2&size=1")).andExpect(status().isOk()).andReturn());
        assertThat(page1.path("total").asLong()).isEqualTo(total);
        assertThat(page1.path("list").size()).isEqualTo(1);
        assertThat(page2.path("list").size()).isEqualTo(1);
        long id1 = page1.path("list").get(0).path("id").asLong();
        long id2 = page2.path("list").get(0).path("id").asLong();
        assertThat(id1).isNotEqualTo(id2);
        assertThat(id1).isIn(first, second);
        assertThat(id2).isIn(first, second);

        // 越界页返回空列表但不报错（列表接口宽容）
        JsonNode beyond = body(mvc.perform(get("/api/surveys?page=" + (total + 5) + "&size=1"))
                .andExpect(status().isOk()).andReturn());
        assertThat(beyond.path("list").size()).isZero();
        assertThat(beyond.path("total").asLong()).isEqualTo(total);
    }

    /** 非法分页参数按默认处理，不报错（size 超上限回落到 10）。 */
    @Test
    void listPublic_toleratesBadPagingParams() throws Exception {
        JsonNode data = body(mvc.perform(get("/api/surveys?page=0&size=99999")).andExpect(status().isOk()).andReturn());
        assertThat(data.path("page").asInt()).isEqualTo(Constants.DEFAULT_PAGE);
        assertThat(data.path("size").asInt()).isEqualTo(Constants.DEFAULT_SIZE);

        // ?page=abc 是参数类型不匹配，按 40001 返回而不是 500
        MvcResult bad = mvc.perform(get("/api/surveys?page=abc")).andExpect(status().isBadRequest()).andReturn();
        assertThat(json(bad).path("code").asInt()).isEqualTo(40001);
    }

    /* ---------------- DM-02：已完成标记 ---------------- */

    /** 登录用户已提交过的问卷：列表与详情都要带 submitted=true 与 sheetId（FR-02、FR-06）。 */
    @Test
    void submittedSurvey_isFlaggedWithSheetId_forOwnerOnly() throws Exception {
        String mark = "SB-" + UUID.randomUUID().toString().substring(0, 8);
        long surveyId = insertSurvey(mark + " 已答", Constants.SURVEY_PUBLISHED, Constants.NOT_DELETED);
        insertQuestion(surveyId, Constants.Q_TYPE_SINGLE, "单选题一", 1, 1, null);

        MockHttpSession session = login("USER");
        long uid = ((Number) session.getAttribute(Constants.SESSION_UID)).longValue();
        long sheetId = insertSheet(surveyId, uid);

        JsonNode list = body(mvc.perform(get("/api/surveys?page=1&size=100").session(session))
                .andExpect(status().isOk()).andReturn()).path("list");
        JsonNode mine = null;
        for (JsonNode row : list) {
            if (row.path("id").asLong() == surveyId) {
                mine = row;
            }
        }
        assertThat(mine).isNotNull();
        assertThat(mine.path("submitted").asBoolean()).isTrue();
        assertThat(mine.path("sheetId").asLong()).isEqualTo(sheetId);

        JsonNode detail = body(mvc.perform(get("/api/surveys/" + surveyId).session(session))
                .andExpect(status().isOk()).andReturn());
        assertThat(detail.path("submitted").asBoolean()).isTrue();
        assertThat(detail.path("sheetId").asLong()).isEqualTo(sheetId);
        assertThat(detail.path("closed").asBoolean()).isFalse();

        // 另一个用户看不到别人的「已完成」
        MockHttpSession other = login("USER");
        JsonNode foreign = body(mvc.perform(get("/api/surveys/" + surveyId).session(other))
                .andExpect(status().isOk()).andReturn());
        assertThat(foreign.path("submitted").asBoolean()).isFalse();
        assertThat(foreign.path("sheetId").isNull()).isTrue();
    }

    /* ---------------- DM-03：详情结构 ---------------- */

    /** FR-03/DM-03：题目与选项按 sort_order 升序；题型是 DDL 的 1/2/3；max_choice 可为 NULL；逻辑删除的题/选项不呈现。 */
    @Test
    void detail_ordersQuestionsAndOptionsBySortOrder() throws Exception {
        String mark = "DT-" + UUID.randomUUID().toString().substring(0, 8);
        long surveyId = insertSurvey(mark + " 详情", Constants.SURVEY_PUBLISHED, Constants.NOT_DELETED);
        // 故意按 3、1、2 的插入顺序建题，sort_order 才是呈现顺序（验证 SQL 排序而非插入顺序）
        long third = insertQuestion(surveyId, Constants.Q_TYPE_TEXT, "第三题（填空）", 0, 3, null);
        long first = insertQuestion(surveyId, Constants.Q_TYPE_SINGLE, "第一题（单选）", 1, 1, null);
        long second = insertQuestion(surveyId, Constants.Q_TYPE_MULTI, "第二题（多选）", 1, 2, 2);
        long deletedQuestion = insertQuestion(surveyId, Constants.Q_TYPE_SINGLE, "被逻辑删除的题", 1, 4, null);
        jdbc.update("UPDATE question SET is_deleted = 1 WHERE id = ?", deletedQuestion);

        insertOption(first, "选项B", 2, 0);
        insertOption(first, "选项A", 1, 0);
        insertOption(first, "被删的选项", 3, 1);
        insertOption(second, "多选1", 1, 0);
        insertOption(second, "多选2", 2, 0);

        JsonNode data = body(mvc.perform(get("/api/surveys/" + surveyId)).andExpect(status().isOk()).andReturn());
        JsonNode survey = data.path("survey");
        assertThat(survey.path("id").asLong()).isEqualTo(surveyId);
        assertThat(survey.path("title").asText()).isEqualTo(mark + " 详情");
        // question_count 只数未删除的题
        assertThat(survey.path("questionCount").asInt()).isEqualTo(3);

        JsonNode questions = data.path("questions");
        assertThat(questions.size()).isEqualTo(3);
        assertThat(questions.get(0).path("id").asLong()).isEqualTo(first);
        assertThat(questions.get(1).path("id").asLong()).isEqualTo(second);
        assertThat(questions.get(2).path("id").asLong()).isEqualTo(third);

        // 题型按 DDL TINYINT 透出（评审项 L-a），必填位翻译为 boolean
        assertThat(questions.get(0).path("type").asInt()).isEqualTo(Constants.Q_TYPE_SINGLE);
        assertThat(questions.get(0).path("required").asBoolean()).isTrue();
        assertThat(questions.get(1).path("type").asInt()).isEqualTo(Constants.Q_TYPE_MULTI);
        assertThat(questions.get(1).path("maxChoice").asInt()).isEqualTo(2);
        assertThat(questions.get(2).path("type").asInt()).isEqualTo(Constants.Q_TYPE_TEXT);
        assertThat(questions.get(2).path("required").asBoolean()).isFalse();
        // 填空题不限多选数：NULL 原样透出为 JSON null
        assertThat(questions.get(2).path("maxChoice").isNull()).isTrue();

        JsonNode options = questions.get(0).path("options");
        assertThat(options.size()).isEqualTo(2);
        assertThat(options.get(0).path("content").asText()).isEqualTo("选项A");
        assertThat(options.get(1).path("content").asText()).isEqualTo("选项B");
        assertThat(questions.get(2).path("options").size()).isZero();
    }

    /** BR-03：草稿问卷 / 已删除 / 不存在的 id 一律 40401（不用 403，避免泄露存在性）。 */
    @Test
    void detail_notPublished_returns40401() throws Exception {
        String mark = "NF-" + UUID.randomUUID().toString().substring(0, 8);
        long draft = insertSurvey(mark + " 草稿", Constants.SURVEY_DRAFT, Constants.NOT_DELETED);
        long closed = insertSurvey(mark + " 已关闭", Constants.SURVEY_CLOSED, Constants.NOT_DELETED);
        long deleted = insertSurvey(mark + " 已删除", Constants.SURVEY_PUBLISHED, Constants.DELETED);

        for (long id : new long[]{draft, closed, deleted, 99999999L}) {
            MvcResult result = mvc.perform(get("/api/surveys/" + id)).andExpect(status().isNotFound()).andReturn();
            assertThat(json(result).path("code").asInt()).isEqualTo(40401);
            assertThat(json(result).path("msg").asText()).contains("问卷不存在或未发布");
        }
    }

    /** 路径参数不是数字：按参数校验失败（40001），不是 500。 */
    @Test
    void detail_nonNumericId_returns40001() throws Exception {
        MvcResult result = mvc.perform(get("/api/surveys/abc")).andExpect(status().isBadRequest()).andReturn();
        assertThat(json(result).path("code").asInt()).isEqualTo(40001);
    }

    /* ---------------- 评审项 Z1：时区定案实测 ---------------- */

    /**
     * Z1 定案 Asia/Shanghai 的实测证据：
     * <ol>
     *   <li>连接会话时区已生效（NOW() 与 UTC_TIMESTAMP() 相差 8 小时）；</li>
     *   <li>注册写入的 create_time 落库字面量 = 北京墙钟，既不是 UTC 也不是本机（UTC+9）墙钟；</li>
     *   <li>同一行的绝对时刻与真实 epoch 一致（只换表示、不换瞬间）。</li>
     * </ol>
     */
    @Test
    void timezone_sessionIsShanghai_andCreatedRowsStoreBeijingWallClock() throws Exception {
        Integer offset = jdbc.queryForObject("SELECT TIMESTAMPDIFF(SECOND, UTC_TIMESTAMP(), NOW())", Integer.class);
        assertThat(offset).isEqualTo(8 * 3600);

        String username = "tz" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        usernames.add(username);
        ObjectNode payload = JSON.createObjectNode();
        payload.put("username", username);
        payload.put("password", "It" + UUID.randomUUID().toString().replace("-", "").substring(0, 18));
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                .content(payload.toString()))
                .andExpect(status().isOk());

        // DATE_FORMAT 取回的是库里真实存的字面量（不经驱动做时区换算）
        String literal = jdbc.queryForObject(
                "SELECT DATE_FORMAT(create_time, '%Y-%m-%d %H:%i:%s') FROM sys_user WHERE username = ?",
                String.class, username);
        assertThat(literal).isNotNull();
        LocalDateTime stored = LocalDateTime.parse(literal, SQL_DT);

        LocalDateTime beijing = ZonedDateTime.now(ZoneId.of(Constants.APP_TIME_ZONE)).toLocalDateTime();
        LocalDateTime tokyo = ZonedDateTime.now(ZoneId.of("Asia/Tokyo")).toLocalDateTime();
        LocalDateTime utc = ZonedDateTime.now(ZoneId.of("UTC")).toLocalDateTime();

        assertThat(Duration.between(stored, beijing).abs().getSeconds()).isLessThanOrEqualTo(120);
        // 本机是 UTC+9（不是 +8）：若定案错成本机墙钟或 UTC，这两条会立刻失败
        assertThat(Math.abs(Duration.between(stored, tokyo).getSeconds())).isGreaterThanOrEqualTo(1800);
        assertThat(Math.abs(Duration.between(stored, utc).getSeconds())).isGreaterThanOrEqualTo(3600);

        // 绝对时刻没被改坏：落库字面量按 +08 解释后应等于当前 epoch
        long epochFromLiteral = stored.atZone(ZoneId.of(Constants.APP_TIME_ZONE)).toEpochSecond();
        long epochNow = System.currentTimeMillis() / 1000L;
        assertThat(Math.abs(epochFromLiteral - epochNow)).isLessThanOrEqualTo(120);

        // 同一连接上 DEFAULT CURRENT_TIMESTAMP 与显式 NOW() 同源（第 4 步写 submit_time 依赖这点）
        LocalDateTime nowOnSession = jdbc.queryForObject("SELECT NOW()", LocalDateTime.class);
        assertThat(LocalTime.now(ZoneId.of(Constants.APP_TIME_ZONE)).getHour())
                .isEqualTo(nowOnSession.getHour());
    }
}
