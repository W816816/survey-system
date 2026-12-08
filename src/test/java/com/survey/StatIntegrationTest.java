package com.survey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.survey.common.Constants;
import com.survey.service.StatService;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * §9 第 6 步集成测试：问卷统计（方案 §4.9、§4.3、§6.2；验收 DM-15）。
 *
 * <p>连真实 MySQL（库 {@code survey_system_test}，方案 §10）。造数自清：
 * {@code @AfterEach} 按外键顺序 answer_detail → answer_sheet → question_option → question → survey → sys_user 清理，
 * 不污染基线演示数据。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StatIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    private final List<Long> surveyIds = new ArrayList<>();
    private final List<String> usernames = new ArrayList<>();

    private static final class Account {
        private final MockHttpSession session;
        private final long uid;

        private Account(MockHttpSession session, long uid) {
            this.session = session;
            this.uid = uid;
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
        if (!usernames.isEmpty()) {
            String in = placeholders(usernames.size());
            jdbc.update("DELETE FROM sys_user WHERE username IN (" + in + ")", usernames.toArray());
        }
        surveyIds.clear();
        usernames.clear();
    }

    /* ---------------- 辅助造数 ---------------- */

    private Account login(boolean admin, boolean canPublish) throws Exception {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        usernames.add(username);
        ObjectNode payload = JSON.createObjectNode();
        payload.put("username", username);
        payload.put("password", "St" + UUID.randomUUID().toString().replace("-", "").substring(0, 18));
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
        return new Account(session, uid);
    }

    private long insertSurvey(String title, int status, long creatorId, int isDeleted) {
        long id = insertReturningKey(
                "INSERT INTO survey (title, description, status, creator_id, is_deleted) VALUES (?, '第6步统计测试', ?, ?, ?)",
                ps -> {
                    ps.setString(1, title);
                    ps.setInt(2, status);
                    ps.setLong(3, creatorId);
                    ps.setInt(4, isDeleted);
                });
        surveyIds.add(id);
        return id;
    }

    private long insertQuestion(long surveyId, int type, String title, int isRequired, int sortOrder,
                                Integer maxChoice, int isDeleted) {
        return insertReturningKey(
                "INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice, is_deleted)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                ps -> {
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
                    ps.setInt(7, isDeleted);
                });
    }

    private long insertOption(long questionId, String content, int sortOrder, int isDeleted) {
        return insertReturningKey(
                "INSERT INTO question_option (question_id, content, sort_order, is_deleted) VALUES (?, ?, ?, ?)",
                ps -> {
                    ps.setLong(1, questionId);
                    ps.setString(2, content);
                    ps.setInt(3, sortOrder);
                    ps.setInt(4, isDeleted);
                });
    }

    private long insertSheet(long surveyId, long userId, Integer durationSec) {
        return insertReturningKey(
                "INSERT INTO answer_sheet (survey_id, user_id, duration_sec) VALUES (?, ?, ?)",
                ps -> {
                    ps.setLong(1, surveyId);
                    ps.setLong(2, userId);
                    if (durationSec == null) {
                        ps.setNull(3, java.sql.Types.INTEGER);
                    } else {
                        ps.setInt(3, durationSec);
                    }
                });
    }

    private void insertOptionDetail(long sheetId, long questionId, long optionId) {
        jdbc.update("INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value) VALUES (?, ?, ?, NULL)",
                sheetId, questionId, optionId);
    }

    private void insertTextDetail(long sheetId, long questionId, String textValue) {
        jdbc.update("INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value) VALUES (?, ?, NULL, ?)",
                sheetId, questionId, textValue);
    }

    @FunctionalInterface
    private interface Binder {
        void bind(PreparedStatement ps) throws java.sql.SQLException;
    }

    private long insertReturningKey(String sql, Binder binder) {
        GeneratedKeyHolder holder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            binder.bind(ps);
            return ps;
        }, holder);
        return holder.getKey().longValue();
    }

    private static String placeholders(int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            builder.append(i == 0 ? "?" : ",?");
        }
        return builder.toString();
    }

    private static JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    private static JsonNode data(MvcResult result) throws Exception {
        JsonNode body = json(result);
        assertThat(result.getResponse().getStatus()).as("HTTP 状态: %s", body).isEqualTo(200);
        assertThat(body.path("code").asInt()).as("业务码: %s", body).isEqualTo(0);
        return body.path("data");
    }

    /* ---------------- 测试用例 ---------------- */

    /**
     * DM-15 / §4.9 核心统计：
     * - 单选题人数与占比正确；
     * - 多选题分母 = 有效答卷数（3 份），而非勾选人次总和（7 人次），各选项占比之和 > 100%；
     * - 填空题列出非空原文，过滤 NULL 与纯空白；
     * - 已关闭问卷仍可正常统计。
     */
    @Test
    void surveyStat_singleMultiOver100AndTextFiltering() throws Exception {
        Account admin = login(true, true);
        Account u1 = login(false, false);
        Account u2 = login(false, false);
        Account u3 = login(false, false);

        long surveyId = insertSurvey("第6步 综合统计测试", Constants.SURVEY_CLOSED, admin.uid, Constants.NOT_DELETED);
        long qSingle = insertQuestion(surveyId, Constants.Q_TYPE_SINGLE, "最喜欢的教学方式", Constants.FLAG_YES, 1, null, Constants.NOT_DELETED);
        long sOptA = insertOption(qSingle, "线下授课", 1, Constants.NOT_DELETED);
        long sOptB = insertOption(qSingle, "实验上机", 2, Constants.NOT_DELETED);
        long sOptC = insertOption(qSingle, "线上录播", 3, Constants.NOT_DELETED);

        long qMulti = insertQuestion(surveyId, Constants.Q_TYPE_MULTI, "希望增加的内容（可多选）", Constants.FLAG_YES, 2, null, Constants.NOT_DELETED);
        long mOpt1 = insertOption(qMulti, "项目实战", 1, Constants.NOT_DELETED);
        long mOpt2 = insertOption(qMulti, "代码评审", 2, Constants.NOT_DELETED);
        long mOpt3 = insertOption(qMulti, "答疑辅导", 3, Constants.NOT_DELETED);

        long qText = insertQuestion(surveyId, Constants.Q_TYPE_TEXT, "其他建议", Constants.FLAG_NO, 3, null, Constants.NOT_DELETED);

        long sheet1 = insertSheet(surveyId, u1.uid, 60);
        insertOptionDetail(sheet1, qSingle, sOptA);
        insertOptionDetail(sheet1, qMulti, mOpt1);
        insertOptionDetail(sheet1, qMulti, mOpt2);
        insertTextDetail(sheet1, qText, "建议多安排数据库调优实验");

        long sheet2 = insertSheet(surveyId, u2.uid, 85);
        insertOptionDetail(sheet2, qSingle, sOptA);
        insertOptionDetail(sheet2, qMulti, mOpt1);
        insertOptionDetail(sheet2, qMulti, mOpt2);
        insertOptionDetail(sheet2, qMulti, mOpt3);
        // 纯空白脏数据应被过滤，不计入有效原文列表与有效作答数
        insertTextDetail(sheet2, qText, "   \t  ");

        long sheet3 = insertSheet(surveyId, u3.uid, 110);
        insertOptionDetail(sheet3, qSingle, sOptB);
        insertOptionDetail(sheet3, qMulti, mOpt1);
        insertOptionDetail(sheet3, qMulti, mOpt3);
        insertTextDetail(sheet3, qText, "希望开放周末机房");

        JsonNode stat = data(mvc.perform(get("/api/admin/surveys/" + surveyId + "/stat").session(admin.session))
                .andReturn());

        assertThat(stat.path("surveyId").asLong()).isEqualTo(surveyId);
        assertThat(stat.path("status").asInt()).isEqualTo(Constants.SURVEY_CLOSED);
        assertThat(stat.path("statusName").asText()).isEqualTo("已关闭");
        assertThat(stat.path("sheetCount").asInt()).isEqualTo(3);

        JsonNode questions = stat.path("questions");
        assertThat(questions).hasSize(3);

        // Q1 单选：2/3=66.7%, 1/3=33.3%, 0/3=0.0%
        JsonNode single = questions.get(0);
        assertThat(single.path("questionId").asLong()).isEqualTo(qSingle);
        assertThat(single.path("answeredCount").asInt()).isEqualTo(3);
        assertThat(single.path("deleted").asBoolean()).isFalse();
        assertThat(single.path("options")).hasSize(3);
        assertThat(single.path("options").get(0).path("count").asInt()).isEqualTo(2);
        assertThat(single.path("options").get(0).path("percent").asDouble()).isEqualTo(66.7);
        assertThat(single.path("options").get(1).path("count").asInt()).isEqualTo(1);
        assertThat(single.path("options").get(1).path("percent").asDouble()).isEqualTo(33.3);
        assertThat(single.path("options").get(2).path("count").asInt()).isEqualTo(0);
        assertThat(single.path("options").get(2).path("percent").asDouble()).isEqualTo(0.0);

        // Q2 多选：分母=3（答卷数），不是 7（勾选人次）；占比=100.0 + 66.7 + 66.7 = 233.4% > 100%
        JsonNode multi = questions.get(1);
        assertThat(multi.path("questionId").asLong()).isEqualTo(qMulti);
        assertThat(multi.path("answeredCount").asInt()).isEqualTo(3);
        double pct1 = multi.path("options").get(0).path("percent").asDouble();
        double pct2 = multi.path("options").get(1).path("percent").asDouble();
        double pct3 = multi.path("options").get(2).path("percent").asDouble();
        assertThat(multi.path("options").get(0).path("count").asInt()).isEqualTo(3);
        assertThat(multi.path("options").get(1).path("count").asInt()).isEqualTo(2);
        assertThat(multi.path("options").get(2).path("count").asInt()).isEqualTo(2);
        assertThat(pct1).isEqualTo(100.0);
        assertThat(pct2).isEqualTo(66.7);
        assertThat(pct3).isEqualTo(66.7);
        assertThat(pct1 + pct2 + pct3).isGreaterThan(100.0);

        // Q3 填空：只保留非空原文，排除纯空白
        JsonNode textQ = questions.get(2);
        assertThat(textQ.path("questionId").asLong()).isEqualTo(qText);
        assertThat(textQ.path("answeredCount").asInt()).isEqualTo(2);
        List<String> texts = new ArrayList<>();
        for (JsonNode t : textQ.path("texts")) {
            texts.add(t.asText());
        }
        assertThat(texts).containsExactlyInAnyOrder("建议多安排数据库调优实验", "希望开放周末机房");
    }

    /**
     * 0 份答卷空态：
     * - sheetCount = 0，未删题目与未删选项全为 0 人 / 0.0% / 空文本列表，无除零错误；
     * - 无答卷引用的已逻辑删除题目/选项不出现。
     */
    @Test
    void surveyStat_zeroSheets_returnsZeroPercentAndSkipsUnreferencedDeleted() throws Exception {
        Account admin = login(true, true);
        long surveyId = insertSurvey("第6步 零答卷测试", Constants.SURVEY_PUBLISHED, admin.uid, Constants.NOT_DELETED);

        long qNormal = insertQuestion(surveyId, Constants.Q_TYPE_SINGLE, "正常单选题", Constants.FLAG_YES, 1, null, Constants.NOT_DELETED);
        insertOption(qNormal, "选项一", 1, Constants.NOT_DELETED);
        insertOption(qNormal, "已删无答卷选项", 2, Constants.DELETED);
        insertQuestion(surveyId, Constants.Q_TYPE_TEXT, "正常填空题", Constants.FLAG_NO, 2, null, Constants.NOT_DELETED);
        insertQuestion(surveyId, Constants.Q_TYPE_TEXT, "已删无答卷题目", Constants.FLAG_NO, 3, null, Constants.DELETED);

        JsonNode stat = data(mvc.perform(get("/api/admin/surveys/" + surveyId + "/stat").session(admin.session))
                .andReturn());

        assertThat(stat.path("sheetCount").asInt()).isEqualTo(0);
        JsonNode questions = stat.path("questions");
        assertThat(questions).hasSize(2);
        assertThat(questions.get(0).path("options")).hasSize(1);
        assertThat(questions.get(0).path("options").get(0).path("count").asInt()).isEqualTo(0);
        assertThat(questions.get(0).path("options").get(0).path("percent").asDouble()).isEqualTo(0.0);
        assertThat(questions.get(1).path("texts")).isEmpty();
    }

    /**
     * §4.3 逻辑删除还原口径：
     * - 被逻辑删除的题目（含单选与填空），若有效答卷仍引用了其 id，按原 id 还原文案并标注「（已删除）」；
     * - 被逻辑删除的选项，若有效答卷仍引用了其 id，按原 id 还原文案并标注「（已删除）」；
     * - 被逻辑删除但从未被答卷引用的选项/题目不冗余出现。
     */
    @Test
    void surveyStat_restoresSoftDeletedReferencedQuestionAndOptionWithLabel() throws Exception {
        Account admin = login(true, true);
        Account u1 = login(false, false);
        Account u2 = login(false, false);

        long surveyId = insertSurvey("第6步 逻辑删除还原测试", Constants.SURVEY_PUBLISHED, admin.uid, Constants.NOT_DELETED);

        // Q1：整个单选题提交后被逻辑删除（连带选项 is_deleted=1）
        long qDeletedSingle = insertQuestion(surveyId, Constants.Q_TYPE_SINGLE, "历史已删单选", Constants.FLAG_YES, 1, null, Constants.NOT_DELETED);
        long q1OptChosen = insertOption(qDeletedSingle, "曾被选中的旧项", 1, Constants.NOT_DELETED);
        long q1OptUnused = insertOption(qDeletedSingle, "无人选的旧项", 2, Constants.NOT_DELETED);

        // Q2：题目未删除，但其中一个被选中的选项与一个无人选的选项被逻辑删除
        long qMulti = insertQuestion(surveyId, Constants.Q_TYPE_MULTI, "保留多选题", Constants.FLAG_YES, 2, null, Constants.NOT_DELETED);
        long q2OptKeep = insertOption(qMulti, "保留选项", 1, Constants.NOT_DELETED);
        long q2OptDeletedUsed = insertOption(qMulti, "下架但有人选的选项", 2, Constants.NOT_DELETED);
        long q2OptDeletedUnused = insertOption(qMulti, "下架且无人选的选项", 3, Constants.NOT_DELETED);

        // Q3：填空题提交后被逻辑删除
        long qDeletedText = insertQuestion(surveyId, Constants.Q_TYPE_TEXT, "历史已删填空", Constants.FLAG_NO, 3, null, Constants.NOT_DELETED);

        long sheet1 = insertSheet(surveyId, u1.uid, 40);
        insertOptionDetail(sheet1, qDeletedSingle, q1OptChosen);
        insertOptionDetail(sheet1, qMulti, q2OptKeep);
        insertOptionDetail(sheet1, qMulti, q2OptDeletedUsed);
        insertTextDetail(sheet1, qDeletedText, "历史填空原文A");

        long sheet2 = insertSheet(surveyId, u2.uid, 50);
        insertOptionDetail(sheet2, qDeletedSingle, q1OptChosen);
        insertOptionDetail(sheet2, qMulti, q2OptKeep);
        insertTextDetail(sheet2, qDeletedText, "历史填空原文B");

        // 模拟运行期逻辑删除（§4.3）
        jdbc.update("UPDATE question SET is_deleted = 1 WHERE id = ?", qDeletedSingle);
        jdbc.update("UPDATE question_option SET is_deleted = 1 WHERE question_id = ?", qDeletedSingle);
        jdbc.update("UPDATE question_option SET is_deleted = 1 WHERE id IN (?, ?)", q2OptDeletedUsed, q2OptDeletedUnused);
        jdbc.update("UPDATE question SET is_deleted = 1 WHERE id = ?", qDeletedText);

        JsonNode stat = data(mvc.perform(get("/api/admin/surveys/" + surveyId + "/stat").session(admin.session))
                .andReturn());

        assertThat(stat.path("sheetCount").asInt()).isEqualTo(2);
        JsonNode questions = stat.path("questions");
        assertThat(questions).hasSize(3);

        // Q1：已删单选题还原并标注「（已删除）」，只还原被引用的旧选项（无人选的已删选项不冗余出现）
        JsonNode rQ1 = questions.get(0);
        assertThat(rQ1.path("questionId").asLong()).isEqualTo(qDeletedSingle);
        assertThat(rQ1.path("deleted").asBoolean()).isTrue();
        assertThat(rQ1.path("title").asText()).isEqualTo("历史已删单选" + StatService.DELETED_SUFFIX);
        assertThat(rQ1.path("options")).hasSize(1);
        assertThat(rQ1.path("options").get(0).path("optionId").asLong()).isEqualTo(q1OptChosen);
        assertThat(rQ1.path("options").get(0).path("deleted").asBoolean()).isTrue();
        assertThat(rQ1.path("options").get(0).path("content").asText()).isEqualTo("曾被选中的旧项" + StatService.DELETED_SUFFIX);
        assertThat(rQ1.path("options").get(0).path("count").asInt()).isEqualTo(2);
        assertThat(rQ1.path("options").get(0).path("percent").asDouble()).isEqualTo(100.0);

        // Q2：未删题，保留选项 + 被引用的已删选项（标注「（已删除）」），未引用的已删选项不出现
        JsonNode rQ2 = questions.get(1);
        assertThat(rQ2.path("deleted").asBoolean()).isFalse();
        assertThat(rQ2.path("options")).hasSize(2);
        assertThat(rQ2.path("options").get(0).path("optionId").asLong()).isEqualTo(q2OptKeep);
        assertThat(rQ2.path("options").get(0).path("deleted").asBoolean()).isFalse();
        assertThat(rQ2.path("options").get(0).path("count").asInt()).isEqualTo(2);
        assertThat(rQ2.path("options").get(0).path("percent").asDouble()).isEqualTo(100.0);
        assertThat(rQ2.path("options").get(1).path("optionId").asLong()).isEqualTo(q2OptDeletedUsed);
        assertThat(rQ2.path("options").get(1).path("deleted").asBoolean()).isTrue();
        assertThat(rQ2.path("options").get(1).path("content").asText()).isEqualTo("下架但有人选的选项" + StatService.DELETED_SUFFIX);
        assertThat(rQ2.path("options").get(1).path("count").asInt()).isEqualTo(1);
        assertThat(rQ2.path("options").get(1).path("percent").asDouble()).isEqualTo(50.0);

        // Q3：已删填空题还原并标注「（已删除）」，原文照常列出
        JsonNode rQ3 = questions.get(2);
        assertThat(rQ3.path("questionId").asLong()).isEqualTo(qDeletedText);
        assertThat(rQ3.path("deleted").asBoolean()).isTrue();
        assertThat(rQ3.path("title").asText()).isEqualTo("历史已删填空" + StatService.DELETED_SUFFIX);
        List<String> texts = new ArrayList<>();
        for (JsonNode t : rQ3.path("texts")) {
            texts.add(t.asText());
        }
        assertThat(texts).containsExactlyInAnyOrder("历史填空原文A", "历史填空原文B");

        // 防止未使用变量告警的显式断言（q1OptUnused 已被确认未出现在 rQ1.options 中）
        assertThat(q1OptUnused).isPositive();
    }

    /**
     * 权限与跨用户越权、不存在/已逻辑删除问卷校验（对齐 §4.1、§6.3、DM-17）：
     * - 未登录 → 401 / 40101；
     * - 普通 USER → /api/admin 40301、/api/my-admin 40301；
     * - can_publish USER A → /api/admin 40301；/api/my-admin 查自己卷 200；查别人卷 40401（不泄露存在性）；
     * - ADMIN → 可查所有未删卷；查不存在或已逻辑删除问卷 → 404 / 40401。
     */
    @Test
    void surveyStat_authAndOwnershipAndNotFound() throws Exception {
        Account admin = login(true, true);
        Account publisherA = login(false, true);
        Account publisherB = login(false, true);
        Account plainUser = login(false, false);

        long surveyA = insertSurvey("发布者A的问卷", Constants.SURVEY_PUBLISHED, publisherA.uid, Constants.NOT_DELETED);
        long surveyB = insertSurvey("发布者B的问卷", Constants.SURVEY_PUBLISHED, publisherB.uid, Constants.NOT_DELETED);
        long deletedSurvey = insertSurvey("已逻辑删除的问卷", Constants.SURVEY_PUBLISHED, admin.uid, Constants.DELETED);

        // 未登录 → 401 / 40101
        MvcResult guestAdmin = mvc.perform(get("/api/admin/surveys/" + surveyA + "/stat")).andReturn();
        assertThat(guestAdmin.getResponse().getStatus()).isEqualTo(401);
        assertThat(json(guestAdmin).path("code").asInt()).isEqualTo(40101);

        MvcResult guestMy = mvc.perform(get("/api/my-admin/surveys/" + surveyA + "/stat")).andReturn();
        assertThat(guestMy.getResponse().getStatus()).isEqualTo(401);
        assertThat(json(guestMy).path("code").asInt()).isEqualTo(40101);

        // 普通 USER → 403 / 40301
        MvcResult plainAdmin = mvc.perform(get("/api/admin/surveys/" + surveyA + "/stat").session(plainUser.session))
                .andReturn();
        assertThat(plainAdmin.getResponse().getStatus()).isEqualTo(403);
        assertThat(json(plainAdmin).path("code").asInt()).isEqualTo(40301);

        MvcResult plainMy = mvc.perform(get("/api/my-admin/surveys/" + surveyA + "/stat").session(plainUser.session))
                .andReturn();
        assertThat(plainMy.getResponse().getStatus()).isEqualTo(403);
        assertThat(json(plainMy).path("code").asInt()).isEqualTo(40301);

        // can_publish USER A 访 /api/admin → 403 / 40301（BR-13）
        MvcResult pubOnAdmin = mvc.perform(get("/api/admin/surveys/" + surveyA + "/stat").session(publisherA.session))
                .andReturn();
        assertThat(pubOnAdmin.getResponse().getStatus()).isEqualTo(403);
        assertThat(json(pubOnAdmin).path("code").asInt()).isEqualTo(40301);

        // can_publish USER A 访自己的卷 → 200
        JsonNode ownStat = data(mvc.perform(get("/api/my-admin/surveys/" + surveyA + "/stat")
                .session(publisherA.session)).andReturn());
        assertThat(ownStat.path("surveyId").asLong()).isEqualTo(surveyA);

        // can_publish USER A 越权访 USER B 的卷 → 404 / 40401
        MvcResult crossUser = mvc.perform(get("/api/my-admin/surveys/" + surveyB + "/stat")
                .session(publisherA.session)).andReturn();
        assertThat(crossUser.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(crossUser).path("code").asInt()).isEqualTo(40401);

        // ADMIN 可查任意创建人的未删除问卷 → 200
        JsonNode adminSeeA = data(mvc.perform(get("/api/admin/surveys/" + surveyA + "/stat")
                .session(admin.session)).andReturn());
        assertThat(adminSeeA.path("surveyId").asLong()).isEqualTo(surveyA);

        // 已逻辑删除的问卷 → 404 / 40401
        MvcResult deletedRes = mvc.perform(get("/api/admin/surveys/" + deletedSurvey + "/stat")
                .session(admin.session)).andReturn();
        assertThat(deletedRes.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(deletedRes).path("code").asInt()).isEqualTo(40401);

        // 不存在的问卷 → 404 / 40401
        MvcResult missingRes = mvc.perform(get("/api/admin/surveys/99999999/stat")
                .session(admin.session)).andReturn();
        assertThat(missingRes.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(missingRes).path("code").asInt()).isEqualTo(40401);
    }
}
