package com.survey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.survey.common.CsvUtil;
import com.survey.service.ExportService;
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
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * §9 第 5 步集成测试：管理端答卷查看 + CSV 导出
 * （验收 DM-13、DM-14、DM-20 的 CSV 部分）。
 *
 * <p>连真实 MySQL（库 {@code survey_system_test}），造数自清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminSheetAndExportIntegrationTest {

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

    private Account login(String role) throws Exception {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        usernames.add(username);
        ObjectNode payload = JSON.createObjectNode();
        payload.put("username", username);
        payload.put("password", "It" + UUID.randomUUID().toString().replace("-", "").substring(0, 18));
        MvcResult registered = mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON).content(payload.toString())).andReturn();
        long uid = json(registered).path("data").path("uid").asLong();
        if ("ADMIN".equals(role)) {
            jdbc.update("UPDATE sys_user SET role = 'ADMIN' WHERE id = ?", uid);
        }
        MvcResult logged = mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON).content(payload.toString())).andReturn();
        return new Account((MockHttpSession) logged.getRequest().getSession(false), uid);
    }

    private interface Binder {
        void bind(PreparedStatement ps) throws Exception;
    }

    private long insert(String sql, Binder binder) {
        GeneratedKeyHolder holder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            try {
                PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                binder.bind(ps);
                return ps;
            } catch (Exception ex) {
                throw new IllegalStateException("造数失败: " + sql, ex);
            }
        }, holder);
        Number key = holder.getKey();
        assertThat(key).isNotNull();
        return key.longValue();
    }

    private long insertSurvey(String title, long creatorId) {
        long id = insert("INSERT INTO survey (title, description, status, creator_id, is_deleted)"
                        + " VALUES (?, '第 5 步造数', 1, ?, 0)",
                ps -> {
                    ps.setString(1, title);
                    ps.setLong(2, creatorId);
                });
        surveyIds.add(id);
        return id;
    }

    private long insertQuestion(long surveyId, int type, String title, int sortOrder, Integer maxChoice) {
        return insert("INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice, is_deleted)"
                        + " VALUES (?,?,?,1,?,?,0)",
                ps -> {
                    ps.setLong(1, surveyId);
                    ps.setInt(2, type);
                    ps.setString(3, title);
                    ps.setInt(4, sortOrder);
                    if (maxChoice == null) {
                        ps.setNull(5, java.sql.Types.INTEGER);
                    } else {
                        ps.setInt(5, maxChoice);
                    }
                });
    }

    private long insertOption(long questionId, String content, int sortOrder) {
        return insert("INSERT INTO question_option (question_id, content, sort_order, is_deleted) VALUES (?,?,?,0)",
                ps -> {
                    ps.setLong(1, questionId);
                    ps.setString(2, content);
                    ps.setInt(3, sortOrder);
                });
    }

    private long insertSheet(long surveyId, long userId, Integer durationSec) {
        return insert("INSERT INTO answer_sheet (survey_id, user_id, duration_sec) VALUES (?,?,?)",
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

    private void insertDetail(long sheetId, long questionId, Long optionId, String textValue) {
        jdbc.update("INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value) VALUES (?,?,?,?)",
                sheetId, questionId, optionId, textValue);
    }

    private JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode data(MvcResult result) throws Exception {
        JsonNode node = json(result);
        assertThat(node.path("code").asInt()).as("msg=" + node.path("msg").asText()).isZero();
        return node.path("data");
    }

    /* ---------------- DM-13：列表 ---------------- */

    /** 列表带提交人与耗时，按 submit_time 倒序；分页 total 正确。 */
    @Test
    void listSheets_hasSubmitterAndDuration_pagedAndNewestFirst() throws Exception {
        Account admin = login("ADMIN");
        Account alice = login("USER");
        Account bob = login("USER");
        long surveyId = insertSurvey("DM13 列表 " + UUID.randomUUID(), admin.uid);
        long questionId = insertQuestion(surveyId, 3, "填空", 1, null);

        long first = insertSheet(surveyId, alice.uid, 96);
        insertDetail(first, questionId, null, "A");
        long second = insertSheet(surveyId, bob.uid, null);
        insertDetail(second, questionId, null, "B");

        JsonNode page = data(mvc.perform(get("/api/admin/sheets")
                .param("surveyId", String.valueOf(surveyId))
                .param("page", "1").param("size", "1")
                .session(admin.session)).andReturn());
        assertThat(page.path("total").asLong()).isEqualTo(2);
        assertThat(page.path("list")).hasSize(1);
        assertThat(page.path("list").get(0).path("sheetId").asLong()).isEqualTo(second);
        assertThat(page.path("list").get(0).path("submitterName").asText()).isNotBlank();
        assertThat(page.path("list").get(0).path("durationSec").isNull()).isTrue();

        JsonNode all = data(mvc.perform(get("/api/admin/sheets")
                .param("surveyId", String.valueOf(surveyId))
                .session(admin.session)).andReturn());
        assertThat(all.path("list").get(1).path("durationSec").asInt()).isEqualTo(96);
        assertThat(all.path("list").get(1).path("submitTime").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
    }

    /** 日期筛选含当日边界；非法日期 40001。 */
    @Test
    void listSheets_filtersByDate_andRejectsBadDate() throws Exception {
        Account admin = login("ADMIN");
        long surveyId = insertSurvey("DM13 日期 " + UUID.randomUUID(), admin.uid);
        long questionId = insertQuestion(surveyId, 3, "填空", 1, null);
        long sheetId = insertSheet(surveyId, admin.uid, 10);
        insertDetail(sheetId, questionId, null, "x");
        jdbc.update("UPDATE answer_sheet SET submit_time = '2026-03-05 13:00:00' WHERE id = ?", sheetId);

        JsonNode hit = data(mvc.perform(get("/api/admin/sheets")
                .param("surveyId", String.valueOf(surveyId))
                .param("from", "2026-03-05").param("to", "2026-03-05")
                .session(admin.session)).andReturn());
        assertThat(hit.path("total").asLong()).isEqualTo(1);

        JsonNode miss = data(mvc.perform(get("/api/admin/sheets")
                .param("surveyId", String.valueOf(surveyId))
                .param("from", "2026-03-06")
                .session(admin.session)).andReturn());
        assertThat(miss.path("total").asLong()).isZero();

        MvcResult bad = mvc.perform(get("/api/admin/sheets").param("from", "2026/03/05")
                .session(admin.session)).andReturn();
        assertThat(bad.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(bad).path("code").asInt()).isEqualTo(40001);

        // 语法匹配但日历不存在：不能落到 MySQL 500，必须 40001（打磨项）
        for (String invalid : new String[]{"2026-02-31", "2026-13-01", "2026-00-10"}) {
            MvcResult unreal = mvc.perform(get("/api/admin/sheets")
                    .param("surveyId", String.valueOf(surveyId))
                    .param("to", invalid).session(admin.session)).andReturn();
            assertThat(unreal.getResponse().getStatus()).as("日期 %s 应 400", invalid).isEqualTo(400);
            assertThat(json(unreal).path("code").asInt()).isEqualTo(40001);
        }
    }

    /** 非 ADMIN 访问 /api/admin/sheets → 403；未登录 → 401。 */
    @Test
    void listSheets_requiresAdmin() throws Exception {
        Account user = login("USER");
        MvcResult forbidden = mvc.perform(get("/api/admin/sheets").session(user.session)).andReturn();
        assertThat(forbidden.getResponse().getStatus()).isEqualTo(403);
        MvcResult guest = mvc.perform(get("/api/admin/sheets")).andReturn();
        assertThat(guest.getResponse().getStatus()).isEqualTo(401);
    }

    /** /api/my-admin/sheets 只能看自己问卷的答卷；别人的问卷 → 40401。 */
    @Test
    void myAdminSheets_scopedToOwnSurveys() throws Exception {
        Account owner = login("USER");
        Account other = login("USER");
        jdbc.update("UPDATE sys_user SET can_publish = 1 WHERE id IN (?, ?)", owner.uid, other.uid);
        long mine = insertSurvey("DM17 我的 " + UUID.randomUUID(), owner.uid);
        long questionId = insertQuestion(mine, 3, "填空", 1, null);
        long sheetId = insertSheet(mine, other.uid, 30);
        insertDetail(sheetId, questionId, null, "own");
        long foreign = insertSurvey("DM17 别人的 " + UUID.randomUUID(), other.uid);

        JsonNode ok = data(mvc.perform(get("/api/my-admin/sheets")
                .param("surveyId", String.valueOf(mine)).session(owner.session)).andReturn());
        assertThat(ok.path("total").asLong()).isEqualTo(1);

        MvcResult denied = mvc.perform(get("/api/my-admin/sheets")
                .param("surveyId", String.valueOf(foreign)).session(owner.session)).andReturn();
        assertThat(denied.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(denied).path("code").asInt()).isEqualTo(40401);
    }

    /* ---------------- DM-13：详情 ---------------- */

    /** 详情按 question.sort_order + option.sort_order 还原，含逻辑删除的题与选项。 */
    @Test
    void sheetDetail_restoresTextOrderAndSoftDeletedRows() throws Exception {
        Account admin = login("ADMIN");
        long surveyId = insertSurvey("DM13 详情 " + UUID.randomUUID(), admin.uid);
        long multi = insertQuestion(surveyId, 2, "多选", 1, 3);
        long multiA = insertOption(multi, "多选A", 1);
        long multiB = insertOption(multi, "多选B", 2);
        long text = insertQuestion(surveyId, 3, "��空", 2, null);
        long sheetId = insertSheet(surveyId, admin.uid, 42);
        insertDetail(sheetId, multi, multiB, null);
        insertDetail(sheetId, text, null, "原文");

        jdbc.update("UPDATE question_option SET is_deleted = 1 WHERE id = ?", multiA);
        jdbc.update("UPDATE question SET is_deleted = 1 WHERE id = ?", text);

        JsonNode detail = data(mvc.perform(get("/api/admin/sheets/" + sheetId)
                .session(admin.session)).andReturn());
        assertThat(detail.path("submitterName").asText()).isNotBlank();
        assertThat(detail.path("durationSec").asInt()).isEqualTo(42);
        JsonNode answers = detail.path("answers");
        assertThat(answers).hasSize(2);
        assertThat(answers.get(0).path("questionId").asLong()).isEqualTo(multi);
        assertThat(answers.get(0).path("options")).hasSize(2);
        assertThat(answers.get(0).path("options").get(0).path("chosen").asBoolean()).isFalse();
        assertThat(answers.get(0).path("options").get(1).path("chosen").asBoolean()).isTrue();
        assertThat(answers.get(1).path("textValue").asText()).isEqualTo("原文");
    }

    @Test
    void sheetDetail_missingSheetIs404() throws Exception {
        Account admin = login("ADMIN");
        MvcResult result = mvc.perform(get("/api/admin/sheets/99999999").session(admin.session)).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(result).path("code").asInt()).isEqualTo(40401);
    }

    /* ---------------- DM-14 / DM-20：CSV 导出 ---------------- */

    /** 导出：BOM、表头列序、多选 "; " 拼接、填空原文、空值留空、RFC 5987 文件名。 */
    @Test
    void exportCsv_hasBomJoinedMultiChoiceAndRfc5987Name() throws Exception {
        Account admin = login("ADMIN");
        String title = "导出卷_" + UUID.randomUUID();
        long surveyId = insertSurvey(title, admin.uid);
        long single = insertQuestion(surveyId, 1, "单选", 1, null);
        long singleA = insertOption(single, "A选项", 1);
        insertOption(single, "B选项", 2);
        long multi = insertQuestion(surveyId, 2, "多选", 2, 3);
        long multiA = insertOption(multi, "甲,含逗号", 1);
        long multiB = insertOption(multi, "乙\"含引号", 2);
        long text = insertQuestion(surveyId, 3, "填空", 3, null);

        long sheetId = insertSheet(surveyId, admin.uid, 125);
        insertDetail(sheetId, single, singleA, null);
        insertDetail(sheetId, multi, multiB, null);
        insertDetail(sheetId, multi, multiA, null);
        insertDetail(sheetId, text, null, "第一行\n第二行,");

        MvcResult result = mvc.perform(get("/api/admin/surveys/" + surveyId + "/export")
                .session(admin.session)).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentType()).contains("text/csv");
        String disposition = result.getResponse().getHeader("Content-Disposition");
        assertThat(disposition).contains("filename*=UTF-8''");
        assertThat(disposition).contains(ExportService.encodeFileName("答卷_" + title + "_"));
        // 文件名时间戳取 Asia/Shanghai（主机是 UTC+9，取系统默认会差一小时）
        String shanghaiNow = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
        assertThat(java.net.URLDecoder.decode(disposition, StandardCharsets.UTF_8))
                .contains("_" + shanghaiNow.substring(0, 10));

        // 原始字节必须以 EF BB BF 开头，否则 Excel 中文乱码（DM-20）
        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertThat(bytes[0] & 0xFF).isEqualTo(0xEF);
        assertThat(bytes[1] & 0xFF).isEqualTo(0xBB);
        assertThat(bytes[2] & 0xFF).isEqualTo(0xBF);

        String csv = new String(bytes, StandardCharsets.UTF_8).substring(1);
        // 表头列序与题号
        assertThat(csv).startsWith("答卷ID,提交人,提交时间,耗时(秒),第1题 单选,第2题 多选,第3题 填空");
        // 多选按 option.sort_order 拼接（甲在乙前，即使插入顺序相反），"; " 分隔；整段含逗号/引号 → 引号包裹
        assertThat(csv).contains(",\"甲,含逗号; 乙\"\"含引号\",");
        // 含换行/逗号的填空被整体引号包裹，不会串列
        assertThat(csv).contains("\"第一行\n第二行,\"");
        // 一行一答卷（引号感知切行）
        assertThat(splitCsv(csv)).hasSize(2);
    }

    /** 一行一答卷：3 份答卷 → 表头 + 3 行（按 RFC 4180 解析，含换行字段不乱行）。 */
    @Test
    void exportCsv_oneRowPerSheet() throws Exception {
        Account admin = login("ADMIN");
        long surveyId = insertSurvey("DM14 行数 " + UUID.randomUUID(), admin.uid);
        long text = insertQuestion(surveyId, 3, "填空", 1, null);
        // 一人一卷（uk_survey_user），3 份答卷必须来自 3 个不同用户
        List<Long> uids = new ArrayList<>();
        uids.add(admin.uid);
        uids.add(login("USER").uid);
        uids.add(login("USER").uid);
        for (int index = 0; index < uids.size(); index++) {
            long sheetId = insertSheet(surveyId, uids.get(index), index);
            insertDetail(sheetId, text, null, "含\n换行" + index);
        }
        MvcResult result = mvc.perform(get("/api/admin/surveys/" + surveyId + "/export")
                .session(admin.session)).andReturn();
        List<String> rows = splitCsv(new String(result.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8).substring(1));
        assertThat(rows).hasSize(4);
    }

    /** 导出鉴权：非 ADMIN 403；/my-admin 越权问卷 40401。 */
    @Test
    void exportCsv_scopedAndProtected() throws Exception {
        Account admin = login("ADMIN");
        Account user = login("USER");
        long surveyId = insertSurvey("DM14 越权 " + UUID.randomUUID(), admin.uid);

        assertThat(mvc.perform(get("/api/admin/surveys/" + surveyId + "/export")
                .session(user.session)).andReturn().getResponse().getStatus()).isEqualTo(403);
        MvcResult denied = mvc.perform(get("/api/my-admin/surveys/" + surveyId + "/export")
                .session(user.session)).andReturn();
        assertThat(denied.getResponse().getStatus()).isEqualTo(403);
    }

    /** CSV 转义单测：含逗号/引号/换行必须整体引号包裹且内部引号双写（§4.7）。 */
    @Test
    void csvEscape_followsRfc4180() {
        assertThat(CsvUtil.escape("普通")).isEqualTo("普通");
        assertThat(CsvUtil.escape("a,b")).isEqualTo("\"a,b\"");
        assertThat(CsvUtil.escape("a\"b")).isEqualTo("\"a\"\"b\"");
        assertThat(CsvUtil.escape("a\nb")).isEqualTo("\"a\nb\"");
        assertThat(CsvUtil.escape(null)).isEmpty();
    }

    /** 极简 RFC 4180 解析：按引号状态切行，只用于断言行列数与单元格内容。 */
    private static List<String> splitCsv(String csv) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        boolean quoted = false;
        boolean atFieldStart = true;
        for (int index = 0; index < csv.length(); index++) {
            char ch = csv.charAt(index);
            if (quoted) {
                if (ch == '"' && index + 1 < csv.length() && csv.charAt(index + 1) == '"') {
                    row.append('"');
                    index++;
                } else if (ch == '"') {
                    quoted = false;
                } else {
                    row.append(ch);
                }
                continue;
            }
            if (ch == '"' && atFieldStart) {
                quoted = true;
                atFieldStart = false;
            } else if (ch == ',') {
                row.append(ch);
                atFieldStart = true;
            } else if (ch == '\r') {
                // 交给 \n 处理
            } else if (ch == '\n') {
                rows.add(row.toString());
                row.setLength(0);
                atFieldStart = true;
            } else {
                row.append(ch);
                atFieldStart = false;
            }
        }
        if (row.length() > 0) {
            rows.add(row.toString());
        }
        return rows;
    }
}
