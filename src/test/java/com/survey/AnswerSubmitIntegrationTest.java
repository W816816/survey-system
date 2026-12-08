package com.survey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.survey.common.Constants;
import com.survey.service.AnswerService;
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
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * §9 第 4 步集成测试：答卷提交 / 一人一卷 / 校验 / 我的答卷 / 单份回看
 * （验收 DM-04、DM-05、DM-06、DM-07 与 V1.2 补的 M3）。
 *
 * <p>连真实 MySQL（库 {@code survey_system_test}，方案 §10）。造数自清：{@code @AfterEach}
 * 按外键顺序 answer_detail → answer_sheet → question_option → question → survey → sys_user 清空。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnswerSubmitIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private AnswerService answerService;

    private final List<Long> surveyIds = new ArrayList<>();
    private final List<Long> sheetIds = new ArrayList<>();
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
        if (!usernames.isEmpty()) {
            jdbc.update("DELETE FROM sys_user WHERE username IN (" + quotes(usernames) + ")");
        }
        sheetIds.clear();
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

    private Account login() throws Exception {
        String username = "a" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        usernames.add(username);
        ObjectNode payload = JSON.createObjectNode();
        payload.put("username", username);
        payload.put("password", "It" + UUID.randomUUID().toString().replace("-", "").substring(0, 18));
        MvcResult registered = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.toString()))
                .andReturn();
        long uid = json(registered).path("data").path("uid").asLong();
        assertThat(uid).isPositive();
        MvcResult logged = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.toString()))
                .andReturn();
        MockHttpSession session = (MockHttpSession) logged.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return new Account(session, uid);
    }

    private long insertSurvey(String title, int status) {
        long creatorId = jdbc.queryForObject("SELECT id FROM sys_user ORDER BY id LIMIT 1", Long.class);
        long id = insertReturningKey("INSERT INTO survey (title, description, status, creator_id, is_deleted)"
                        + " VALUES (?, '第 4 步集成测试造数', ?, ?, 0)",
                ps -> {
                    ps.setString(1, title);
                    ps.setInt(2, status);
                    ps.setLong(3, creatorId);
                });
        surveyIds.add(id);
        return id;
    }

    private long insertQuestion(long surveyId, int type, String title, int isRequired, int sortOrder,
                                Integer maxChoice) {
        return insertReturningKey("INSERT INTO question (survey_id, type, title, is_required, sort_order,"
                        + " max_choice, is_deleted) VALUES (?,?,?,?,?,?,0)",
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
                });
    }

    private long insertOption(long questionId, String content, int sortOrder) {
        return insertReturningKey("INSERT INTO question_option (question_id, content, sort_order, is_deleted)"
                        + " VALUES (?,?,?,0)",
                ps -> {
                    ps.setLong(1, questionId);
                    ps.setString(2, content);
                    ps.setInt(3, sortOrder);
                });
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

    /** 一套「单选 + 多选（上限 2）+ 必填填空 + 非必填填空」的已发布问卷。 */
    private static final class Fixture {
        private final long surveyId;
        private final long singleQuestion;
        private final long singleOptionA;
        private final long singleOptionB;
        private final long multiQuestion;
        private final long multiOptionA;
        private final long multiOptionB;
        private final long multiOptionC;
        private final long requiredTextQuestion;
        private final long optionalTextQuestion;

        private Fixture(long surveyId, long singleQuestion, long singleOptionA, long singleOptionB,
                        long multiQuestion, long multiOptionA, long multiOptionB, long multiOptionC,
                        long requiredTextQuestion, long optionalTextQuestion) {
            this.surveyId = surveyId;
            this.singleQuestion = singleQuestion;
            this.singleOptionA = singleOptionA;
            this.singleOptionB = singleOptionB;
            this.multiQuestion = multiQuestion;
            this.multiOptionA = multiOptionA;
            this.multiOptionB = multiOptionB;
            this.multiOptionC = multiOptionC;
            this.requiredTextQuestion = requiredTextQuestion;
            this.optionalTextQuestion = optionalTextQuestion;
        }
    }

    private Fixture publishedSurvey() {
        long surveyId = insertSurvey("第4步 答卷提交 " + UUID.randomUUID(), Constants.SURVEY_PUBLISHED);
        long single = insertQuestion(surveyId, Constants.Q_TYPE_SINGLE, "单选", Constants.FLAG_YES, 1, null);
        long singleA = insertOption(single, "选项A", 1);
        long singleB = insertOption(single, "选项B", 2);
        long multi = insertQuestion(surveyId, Constants.Q_TYPE_MULTI, "多选", Constants.FLAG_YES, 2, 2);
        long multiA = insertOption(multi, "多选A", 1);
        long multiB = insertOption(multi, "多选B", 2);
        long multiC = insertOption(multi, "多选C", 3);
        long requiredText = insertQuestion(surveyId, Constants.Q_TYPE_TEXT, "必填填空", Constants.FLAG_YES, 3, null);
        long optionalText = insertQuestion(surveyId, Constants.Q_TYPE_TEXT, "非必填填空", Constants.FLAG_NO, 4, null);
        return new Fixture(surveyId, single, singleA, singleB, multi, multiA, multiB, multiC,
                requiredText, optionalText);
    }

    /* ---------------- 请求辅助 ---------------- */

    private JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    private MvcResult submitJson(MockHttpSession session, long surveyId, String body) throws Exception {
        return mvc.perform(post("/api/surveys/" + surveyId + "/answers")
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)).andReturn();
    }

    /** 期望业务码 0，返回 data。 */
    private JsonNode data(MvcResult result) throws Exception {
        JsonNode node = json(result);
        assertThat(node.path("code").asInt()).as("msg=" + node.path("msg").asText()).isZero();
        return node.path("data");
    }

    /** 校验失败统一 400 / 40001，且 data 必须是出错题的 questionId（DM-04「定位首错」）。 */
    private void expectValidateError(MvcResult result, long questionId) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        JsonNode node = json(result);
        assertThat(node.path("code").asInt()).as("msg=" + node.path("msg").asText()).isEqualTo(40001);
        assertThat(node.path("data").asLong()).as("data 应为出错题的 questionId").isEqualTo(questionId);
    }

    private String answersPayload(Fixture fixture, Long singleOption, List<Long> multiOptions,
                                  String requiredText, String optionalText) throws Exception {
        ObjectNode body = JSON.createObjectNode();
        ArrayNode answers = body.putArray("answers");
        if (singleOption != null) {
            ObjectNode item = answers.addObject();
            item.put("questionId", fixture.singleQuestion);
            item.putArray("optionIds").add(singleOption);
        }
        if (multiOptions != null) {
            ObjectNode item = answers.addObject();
            item.put("questionId", fixture.multiQuestion);
            ArrayNode ids = item.putArray("optionIds");
            for (Long optionId : multiOptions) {
                ids.add(optionId);
            }
        }
        if (requiredText != null) {
            ObjectNode item = answers.addObject();
            item.put("questionId", fixture.requiredTextQuestion);
            item.put("textValue", requiredText);
        }
        if (optionalText != null) {
            ObjectNode item = answers.addObject();
            item.put("questionId", fixture.optionalTextQuestion);
            item.put("textValue", optionalText);
        }
        return body.toString();
    }

    private List<Map<String, Object>> details(long sheetId) {
        return jdbc.queryForList("SELECT question_id, option_id, text_value FROM answer_detail"
                + " WHERE sheet_id = ? ORDER BY id", sheetId);
    }

    /* ---------------- DM-04 / DM-06：正常提交 ---------------- */

    /** 单选 1 项 + 多选 2 项 + 两个填空：主表 1 行、明细 5 行（多选 2 行、填空各 1 行）。 */
    @Test
    void submitHappyPath_writesSheetAndDetails() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        MvcResult result = submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionA, List.of(fixture.multiOptionA, fixture.multiOptionC),
                "  必填答案  ", "非必填答案"));
        long sheetId = data(result).path("sheetId").asLong();
        assertThat(sheetId).isPositive();
        sheetIds.add(sheetId);

        Map<String, Object> sheet = jdbc.queryForMap("SELECT survey_id, user_id, duration_sec FROM answer_sheet"
                + " WHERE id = ?", sheetId);
        assertThat(((Number) sheet.get("survey_id")).longValue()).isEqualTo(fixture.surveyId);
        assertThat(((Number) sheet.get("user_id")).longValue()).isEqualTo(user.uid);
        assertThat(sheet.get("duration_sec")).isNull();

        List<Map<String, Object>> rows = details(sheetId);
        assertThat(rows).hasSize(5);
        assertThat(rows).filteredOn(row -> ((Number) row.get("question_id")).longValue() == fixture.singleQuestion)
                .extracting(row -> ((Number) row.get("option_id")).longValue())
                .containsExactly(fixture.singleOptionA);
        assertThat(rows).filteredOn(row -> ((Number) row.get("question_id")).longValue() == fixture.multiQuestion)
                .extracting(row -> ((Number) row.get("option_id")).longValue())
                .containsExactly(fixture.multiOptionA, fixture.multiOptionC);
        assertThat(rows).filteredOn(row -> ((Number) row.get("question_id")).longValue()
                == fixture.requiredTextQuestion)
                .extracting(row -> row.get("text_value"))
                .containsExactly("必填答案");
        assertThat(rows).filteredOn(row -> ((Number) row.get("question_id")).longValue()
                == fixture.optionalTextQuestion)
                .extracting(row -> row.get("text_value"))
                .containsExactly("非必填答案");
    }

    /** 非必填填空留白：不写明细行（方案 §4.5 / BR-07）。 */
    @Test
    void blankOptionalText_writesNoDetailRow() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        long sheetId = data(submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionB, List.of(fixture.multiOptionA), "必填", "   ")))
                .path("sheetId").asLong();
        sheetIds.add(sheetId);

        assertThat(details(sheetId)).hasSize(3);
        assertThat(details(sheetId)).filteredOn(row -> ((Number) row.get("question_id")).longValue()
                == fixture.optionalTextQuestion).isEmpty();
    }

    /** 合法耗时（0~86400）入库（方案 §4.8）；越界存 NULL 但不挡提交。 */
    @Test
    void durationSec_storedInRange_otherwiseNull() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();
        ObjectNode body = (ObjectNode) JSON.readTree(answersPayload(fixture, fixture.singleOptionA,
                List.of(fixture.multiOptionA), "必填", null));
        body.put("durationSec", 125);
        long withDuration = data(submitJson(user.session, fixture.surveyId, body.toString()))
                .path("sheetId").asLong();
        sheetIds.add(withDuration);
        assertThat(((Number) jdbc.queryForMap("SELECT duration_sec FROM answer_sheet WHERE id = ?", withDuration)
                .get("duration_sec")).intValue()).isEqualTo(125);

        Account other = login();
        ObjectNode tooLong = (ObjectNode) JSON.readTree(answersPayload(fixture, fixture.singleOptionA,
                List.of(fixture.multiOptionA), "必填", null));
        tooLong.put("durationSec", 86401);
        long nullDuration = data(submitJson(other.session, fixture.surveyId, tooLong.toString()))
                .path("sheetId").asLong();
        sheetIds.add(nullDuration);
        assertThat(jdbc.queryForMap("SELECT duration_sec FROM answer_sheet WHERE id = ?", nullDuration)
                .get("duration_sec")).isNull();
    }

    /* ---------------- DM-04：逐题校验 ---------------- */

    /** 必填题缺失 → 40001 且 data=该题 id，且不落任何行（校验在写库之前）。 */
    @Test
    void missingRequiredQuestion_rejectedBeforeWrite() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        expectValidateError(submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                null, List.of(fixture.multiOptionA), "必填", null)), fixture.singleQuestion);
        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM answer_sheet WHERE survey_id = ? AND user_id = ?",
                Integer.class, fixture.surveyId, user.uid)).isZero();
    }

    /** 必填填空只填空白 → 40001 且 data=填空 id（trim 后按空处理）。 */
    @Test
    void blankRequiredText_rejected() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        expectValidateError(submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionA, List.of(fixture.multiOptionA), "   ", null)),
                fixture.requiredTextQuestion);
    }

    /** 选项不属于本题 → 40001 且 data=该题 id（DM-04「选项归属」）。 */
    @Test
    void optionFromAnotherQuestion_rejected() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        String body = answersPayload(fixture, fixture.multiOptionA, List.of(fixture.multiOptionA), "必填", null);
        expectValidateError(submitJson(user.session, fixture.surveyId, body), fixture.singleQuestion);
    }

    /** 单选给 2 个选项 → 40001（单选语义必然约束）。 */
    @Test
    void singleChoiceWithTwoOptions_rejected() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        ObjectNode body = (ObjectNode) JSON.readTree(answersPayload(fixture, null,
                List.of(fixture.multiOptionA), "必填", null));
        ObjectNode item = body.withArray("answers").addObject();
        item.put("questionId", fixture.singleQuestion);
        item.putArray("optionIds").add(fixture.singleOptionA).add(fixture.singleOptionB);

        expectValidateError(submitJson(user.session, fixture.surveyId, body.toString()), fixture.singleQuestion);
    }

    /** 多选超 max_choice（上限 2，给 3 项）→ 40001 且 data=该题 id（DM-04）。 */
    @Test
    void multiChoiceOverMax_rejected() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        expectValidateError(submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionA, List.of(fixture.multiOptionA, fixture.multiOptionB, fixture.multiOptionC),
                "必填", null)), fixture.multiQuestion);
    }

    /** 填空超 500 字 → 40001 且 data=该题 id（方案 §4.5 口径：码点数，不是字节数）。 */
    @Test
    void textOverLimit_rejected() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        String tooLong = "字".repeat(Constants.TEXT_ANSWER_MAX + 1);
        expectValidateError(submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionA, List.of(fixture.multiOptionA), tooLong, null)),
                fixture.requiredTextQuestion);
    }

    /** 恰好 500 字必须能过（边界不能实现过度收紧）。 */
    @Test
    void textAtLimit_accepted() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();

        String atLimit = "字".repeat(Constants.TEXT_ANSWER_MAX);
        long sheetId = data(submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionA, List.of(fixture.multiOptionA), atLimit, null)))
                .path("sheetId").asLong();
        sheetIds.add(sheetId);
        assertThat(details(sheetId)).filteredOn(row -> ((Number) row.get("question_id")).longValue()
                == fixture.requiredTextQuestion)
                .extracting(row -> row.get("text_value")).containsExactly(atLimit);
    }

    /* ---------------- DM-05：一人一卷 ---------------- */

    /** 第二次提交 → 40901（HTTP 409），且原答卷与明细不变。 */
    @Test
    void duplicateSubmit_returns40901_andKeepsOriginal() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();
        String first = answersPayload(fixture, fixture.singleOptionA, List.of(fixture.multiOptionA), "第一次", null);

        long sheetId = data(submitJson(user.session, fixture.surveyId, first)).path("sheetId").asLong();
        sheetIds.add(sheetId);
        int detailsBefore = details(sheetId).size();

        MvcResult second = submitJson(user.session, fixture.surveyId,
                answersPayload(fixture, fixture.singleOptionB, List.of(fixture.multiOptionB), "第二次", null));
        assertThat(second.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(second).path("code").asInt()).isEqualTo(40901);

        assertThat(jdbc.queryForObject("SELECT COUNT(1) FROM answer_sheet WHERE survey_id = ? AND user_id = ?",
                Integer.class, fixture.surveyId, user.uid)).isEqualTo(1);
        assertThat(details(sheetId)).hasSize(detailsBefore);
        assertThat(details(sheetId)).filteredOn(row -> ((Number) row.get("question_id")).longValue()
                == fixture.requiredTextQuestion)
                .extracting(row -> row.get("text_value")).containsExactly("第一次");
    }

    /** DM-06 事务边界：submit 必须声明在事务里（单事务写主表 + 明细，失败全回滚）。 */
    @Test
    void submitIsTransactional() throws Exception {
        Transactional annotation = AnswerService.class
                .getMethod("submit", long.class, long.class,
                        com.survey.model.dto.SubmitAnswerDTO.class)
                .getAnnotation(Transactional.class);
        assertThat(annotation).as("AnswerService.submit 必须有 @Transactional（DM-06）").isNotNull();
    }

    /* ---------------- 状态与权限 ---------------- */

    /** 草稿 / 已关闭问卷都不可作答 → 40401（与前台详情同口径，BR-03、BR-11）。 */
    @Test
    void notPublishedSurvey_cannotBeAnswered() throws Exception {
        Account user = login();

        long draft = insertSurvey("草稿 " + UUID.randomUUID(), Constants.SURVEY_DRAFT);
        long draftQuestion = insertQuestion(draft, Constants.Q_TYPE_TEXT, "题", Constants.FLAG_YES, 1, null);
        ObjectNode body = JSON.createObjectNode();
        body.putArray("answers").addObject().put("questionId", draftQuestion).put("textValue", "答");
        MvcResult draftResult = submitJson(user.session, draft, body.toString());
        assertThat(draftResult.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(draftResult).path("code").asInt()).isEqualTo(40401);

        long closed = insertSurvey("已关闭 " + UUID.randomUUID(), Constants.SURVEY_CLOSED);
        long closedQuestion = insertQuestion(closed, Constants.Q_TYPE_TEXT, "题", Constants.FLAG_YES, 1, null);
        ObjectNode closedBody = JSON.createObjectNode();
        closedBody.putArray("answers").addObject().put("questionId", closedQuestion).put("textValue", "答");
        MvcResult closedResult = submitJson(user.session, closed, closedBody.toString());
        assertThat(closedResult.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(closedResult).path("code").asInt()).isEqualTo(40401);
    }

    /** 未登录提交 → 401（@RequireLogin 拦截，§1.3）。 */
    @Test
    void guestCannotSubmit() throws Exception {
        Fixture fixture = publishedSurvey();
        MvcResult result = mvc.perform(post("/api/surveys/" + fixture.surveyId + "/answers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answersPayload(fixture, fixture.singleOptionA,
                                List.of(fixture.multiOptionA), "必填", null)))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(json(result).path("code").asInt()).isEqualTo(40101);
    }

    /** 空 answers → 40001。 */
    @Test
    void emptyAnswers_rejected() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();
        MvcResult result = submitJson(user.session, fixture.surveyId, "{\"answers\":[]}");
        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(result).path("code").asInt()).isEqualTo(40001);
    }

    /* ---------------- DM-07：我的答卷 ---------------- */

    /** 只返回本人答卷，按 submit_time 倒序（同时间按 id 倒序）。 */
    @Test
    void mySheets_onlyOwn_andNewestFirst() throws Exception {
        Fixture first = publishedSurvey();
        Fixture second = publishedSurvey();
        Account user = login();
        Account other = login();

        long sheet1 = data(submitJson(user.session, first.surveyId, answersPayload(first,
                first.singleOptionA, List.of(first.multiOptionA), "一", null))).path("sheetId").asLong();
        long sheet2 = data(submitJson(user.session, second.surveyId, answersPayload(second,
                second.singleOptionA, List.of(second.multiOptionA), "二", null))).path("sheetId").asLong();
        sheetIds.add(sheet1);
        sheetIds.add(sheet2);
        data(submitJson(other.session, first.surveyId, answersPayload(first,
                first.singleOptionB, List.of(first.multiOptionB), "别人", null)));

        JsonNode mine = data(mvc.perform(get("/api/answers/mine").session(user.session)).andReturn());
        List<Long> ids = new ArrayList<>();
        for (JsonNode node : mine) {
            ids.add(node.path("sheetId").asLong());
        }
        assertThat(ids).containsExactly(sheet2, sheet1);
        assertThat(mine.get(0).path("surveyTitle").asText()).startsWith("第4步 答卷提交");
    }

    /* ---------------- M3：单份答卷回看 ---------------- */

    /** 本人回看：按题目呈现返回选项与 chosen 标记、填空原文、提交时间按 Asia/Shanghai 格式。 */
    @Test
    void sheetDetail_restoresAnswerForOwner() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();
        long sheetId = data(submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionB, List.of(fixture.multiOptionA, fixture.multiOptionB), "我的答案", null)))
                .path("sheetId").asLong();
        sheetIds.add(sheetId);

        JsonNode detail = data(mvc.perform(get("/api/answers/" + sheetId).session(user.session)).andReturn());
        assertThat(detail.path("sheetId").asLong()).isEqualTo(sheetId);
        assertThat(detail.path("submitTime").asText()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");

        JsonNode answers = detail.path("answers");
        assertThat(answers).hasSize(4);
        assertThat(answers.get(0).path("questionId").asLong()).isEqualTo(fixture.singleQuestion);
        JsonNode singleOptions = answers.get(0).path("options");
        assertThat(singleOptions).hasSize(2);
        assertThat(singleOptions.get(0).path("chosen").asBoolean()).isFalse();
        assertThat(singleOptions.get(1).path("chosen").asBoolean()).isTrue();

        JsonNode multiOptions = answers.get(1).path("options");
        assertThat(multiOptions.get(0).path("chosen").asBoolean()).isTrue();
        assertThat(multiOptions.get(1).path("chosen").asBoolean()).isTrue();
        assertThat(multiOptions.get(2).path("chosen").asBoolean()).isFalse();

        assertThat(answers.get(2).path("textValue").asText()).isEqualTo("我的答案");
        assertThat(answers.get(3).path("textValue").asText()).isEmpty();
    }

    /** 别人的答卷 → 404（不泄露存在性，§6.1 M3）。未登录 → 401。 */
    @Test
    void sheetDetail_otherUserGets404_guestGets401() throws Exception {
        Fixture fixture = publishedSurvey();
        Account owner = login();
        Account intruder = login();
        long sheetId = data(submitJson(owner.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionA, List.of(fixture.multiOptionA), "我是本人", null))).path("sheetId").asLong();
        sheetIds.add(sheetId);

        MvcResult foreign = mvc.perform(get("/api/answers/" + sheetId).session(intruder.session)).andReturn();
        assertThat(foreign.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(foreign).path("code").asInt()).isEqualTo(40401);

        MvcResult guest = mvc.perform(get("/api/answers/" + sheetId)).andReturn();
        assertThat(guest.getResponse().getStatus()).isEqualTo(401);
    }

    /** 回看要还原「已逻辑删除」的题与选项（§4.3：删除只影响新答卷，历史答卷仍能还原文案）。 */
    @Test
    void sheetDetail_restoresSoftDeletedQuestionAndOption() throws Exception {
        Fixture fixture = publishedSurvey();
        Account user = login();
        long sheetId = data(submitJson(user.session, fixture.surveyId, answersPayload(fixture,
                fixture.singleOptionA, List.of(fixture.multiOptionA), "历史答案", null)))
                .path("sheetId").asLong();
        sheetIds.add(sheetId);

        jdbc.update("UPDATE question_option SET is_deleted = 1 WHERE id = ?", fixture.multiOptionA);
        jdbc.update("UPDATE question SET is_deleted = 1 WHERE id = ?", fixture.requiredTextQuestion);

        JsonNode detail = data(mvc.perform(get("/api/answers/" + sheetId).session(user.session)).andReturn());
        JsonNode answers = detail.path("answers");
        assertThat(answers).hasSize(4);
        assertThat(answers.get(1).path("options")).hasSize(3);
        assertThat(answers.get(1).path("options").get(0).path("chosen").asBoolean()).isTrue();
        assertThat(answers.get(2).path("textValue").asText()).isEqualTo("历史答案");
    }
}
