package com.survey.mapper;

import com.survey.common.SqlLoader;
import com.survey.model.do_.AdminSurveyRow;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionCheckRow;
import com.survey.model.do_.QuestionOption;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端问卷数据访问（方案 §6.2、§9 第 3 步；验收 DM-08 / DM-09 / DM-10 / DM-17）。
 *
 * <p>与 {@link SurveyMapper} 的分工：那个类只管前台只读浏览（status=1），本类管管理端的读写，
 * 管理端可见范围是<b>全部状态</b>的未删除问卷（草稿也要能编辑），因此不能复用前台的 SQL。
 *
 * <p>列表的 status / creator 筛选是<b>白名单列名 + 命名参数</b>拼出来的（见 {@link #FILTERS}），
 * 前端传什么值都只进参数、不进 SQL 文本（DM-19）。
 */
@Repository
public class AdminSurveyMapper {

    private static final String FILE = "admin_survey.sql";

    /** 允许的筛选列：键是接口参数名，值是 SQL 片段（列名硬编码，杜绝拼接注入）。 */
    private static final Map<String, String> FILTERS = new LinkedHashMap<>();

    static {
        FILTERS.put("status", " AND s.status = :status");
        FILTERS.put("creatorId", " AND s.creator_id = :creatorId");
        // ESCAPE 与 AdminSurveyService.likeEscape 配套：用户输入的 % 与 _ 按字面匹配，不当通配符用。
        // 注意 SQL 字面量里必须写两个反斜杠：MySQL 默认反斜杠转义模式下 ESCAPE '\' 是未闭合字符串（1064）。
        FILTERS.put("keyword", " AND s.title LIKE :keyword ESCAPE '\\\\'");
    }

    private final NamedParameterJdbcTemplate jdbc;

    public AdminSurveyMapper(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<AdminSurveyRow> ROW_MAPPER = new RowMapper<AdminSurveyRow>() {
        @Override
        public AdminSurveyRow mapRow(ResultSet rs, int rowNum) throws SQLException {
            AdminSurveyRow row = new AdminSurveyRow();
            row.setId(rs.getLong("id"));
            row.setTitle(rs.getString("title"));
            row.setDescription(rs.getString("description"));
            row.setStatus(rs.getInt("status"));
            row.setCreatorId(rs.getLong("creator_id"));
            row.setCreatorName(rs.getString("creator_name"));
            row.setQuestionCount(rs.getInt("question_count"));
            row.setSheetCount(rs.getInt("sheet_count"));
            row.setCreateTime(toLocalDateTime(rs.getTimestamp("create_time")));
            row.setUpdateTime(toLocalDateTime(rs.getTimestamp("update_time")));
            return row;
        }
    };

    private static final RowMapper<Question> QUESTION_MAPPER = new RowMapper<Question>() {
        @Override
        public Question mapRow(ResultSet rs, int rowNum) throws SQLException {
            Question question = new Question();
            question.setId(rs.getLong("id"));
            question.setSurveyId(rs.getLong("survey_id"));
            question.setType(rs.getInt("type"));
            question.setTitle(rs.getString("title"));
            question.setIsRequired(rs.getInt("is_required"));
            question.setSortOrder(rs.getInt("sort_order"));
            int maxChoice = rs.getInt("max_choice");
            question.setMaxChoice(rs.wasNull() ? null : maxChoice);
            return question;
        }
    };

    private static final RowMapper<QuestionOption> OPTION_MAPPER = new RowMapper<QuestionOption>() {
        @Override
        public QuestionOption mapRow(ResultSet rs, int rowNum) throws SQLException {
            QuestionOption option = new QuestionOption();
            option.setId(rs.getLong("id"));
            option.setQuestionId(rs.getLong("question_id"));
            option.setContent(rs.getString("content"));
            option.setSortOrder(rs.getInt("sort_order"));
            return option;
        }
    };

    private static final RowMapper<QuestionCheckRow> CHECK_MAPPER = new RowMapper<QuestionCheckRow>() {
        @Override
        public QuestionCheckRow mapRow(ResultSet rs, int rowNum) throws SQLException {
            QuestionCheckRow row = new QuestionCheckRow();
            row.setId(rs.getLong("id"));
            row.setType(rs.getInt("type"));
            row.setTitle(rs.getString("title"));
            row.setOptionCount(rs.getInt("option_count"));
            row.setSortOrder(rs.getInt("sort_order"));
            return row;
        }
    };

    /* ---------------- 问卷 ---------------- */

    /** DM-08：新建草稿，回自增 id。status 由 service 传（本步恒为草稿 0）。 */
    public long insert(String title, String description, int status, long creatorId) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("title", title)
                .addValue("description", description)
                .addValue("status", status)
                .addValue("creatorId", creatorId);
        GeneratedKeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(SqlLoader.get(FILE, "insertSurvey"), params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("插入 survey 未取回自增主键");
        }
        return key.longValue();
    }

    /** 管理员视角取单卷（不按创建人过滤）。查不到返回 null，由 service 转 40401。 */
    public AdminSurveyRow findById(long id) {
        return jdbc.query(SqlLoader.get(FILE, "findSurveyById"), new MapSqlParameterSource("id", id), ROW_MAPPER)
                .stream().findFirst().orElse(null);
    }

    /** §4.1 归属校验：/my-admin 只能取到自己创建的问卷，否则 null → 40401。 */
    public AdminSurveyRow findByIdAndCreator(long id, long creatorId) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("creatorId", creatorId);
        return jdbc.query(SqlLoader.get(FILE, "findSurveyByIdAndCreator"), params, ROW_MAPPER)
                .stream().findFirst().orElse(null);
    }

    /**
     * 管理端列表（FR-07）。
     *
     * @param filters 键取自 {@link #FILTERS}，值为 null 的条目忽略
     */
    public List<AdminSurveyRow> list(Map<String, Object> filters, int limit, long offset) {
        MapSqlParameterSource params = buildParams(filters).addValue("limit", limit).addValue("offset", offset);
        // 过滤片段拼完可能正好以 :creatorId 结尾，与 ORDER 之间必须留空格，否则命名参数被吞成 creatorIdORDER
        return jdbc.query(SqlLoader.get(FILE, "listSurveyWhere").replace("/*filters*/", filterSql(filters))
                        + " " + SqlLoader.get(FILE, "listSurveyOrder"),
                params, ROW_MAPPER);
    }

    /** 列表总数（与 {@link #list} 同一套过滤条件）。 */
    public long count(Map<String, Object> filters) {
        String sql = SqlLoader.get(FILE, "countSurveyWhere").replace("/*filters*/", filterSql(filters));
        Long count = jdbc.queryForObject(sql, buildParams(filters), Long.class);
        return count == null ? 0L : count;
    }

    /** DM-08：编辑标题与描述（状态不在此改，见 changeStatus）。返回受影响行数。 */
    public int updateText(long id, String title, String description) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("title", title)
                .addValue("description", description);
        return jdbc.update(SqlLoader.get(FILE, "updateSurvey"), params);
    }

    /**
     * DM-10：状态机转移，SQL 带 {@code status = :from} 条件（CAS）。
     *
     * @return 受影响行数；0 表示当前状态已不是 from（并发或非法转移），由 service 转 40903
     */
    public int changeStatus(long id, int from, int to) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("from", from)
                .addValue("to", to);
        return jdbc.update(SqlLoader.get(FILE, "updateSurveyStatus"), params);
    }

    /** FR-09：问卷逻辑删除。 */
    public int softDelete(long id) {
        return jdbc.update(SqlLoader.get(FILE, "softDeleteSurvey"), new MapSqlParameterSource("id", id));
    }

    /** §4.3 判定依据：该问卷的答卷数。 */
    public int countSheets(long surveyId) {
        Integer count = jdbc.queryForObject(SqlLoader.get(FILE, "countSheets"),
                new MapSqlParameterSource("surveyId", surveyId), Integer.class);
        return count == null ? 0 : count;
    }

    /** DM-09/BR-04：发布校验所需的题目快照。 */
    public List<QuestionCheckRow> listForPublishCheck(long surveyId) {
        return jdbc.query(SqlLoader.get(FILE, "listPublishableQuestions"),
                new MapSqlParameterSource("surveyId", surveyId), CHECK_MAPPER);
    }

    /* ---------------- 题目 ---------------- */

    /** FR-10：批量加题的起始 sort_order。 */
    public int maxQuestionSort(long surveyId) {
        Integer max = jdbc.queryForObject(SqlLoader.get(FILE, "maxQuestionSort"),
                new MapSqlParameterSource("surveyId", surveyId), Integer.class);
        return max == null ? 0 : max;
    }

    public long insertQuestion(Question question) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("surveyId", question.getSurveyId())
                .addValue("type", question.getType())
                .addValue("title", question.getTitle())
                .addValue("isRequired", question.getIsRequired())
                .addValue("sortOrder", question.getSortOrder())
                .addValue("maxChoice", question.getMaxChoice());
        GeneratedKeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(SqlLoader.get(FILE, "insertQuestion"), params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("插入 question 未取回自增主键");
        }
        return key.longValue();
    }

    public Question findQuestionById(long id) {
        return jdbc.query(SqlLoader.get(FILE, "findQuestionById"), new MapSqlParameterSource("id", id), QUESTION_MAPPER)
                .stream().findFirst().orElse(null);
    }

    public List<Question> listQuestions(long surveyId) {
        return jdbc.query(SqlLoader.get(FILE, "listQuestionsAdmin"),
                new MapSqlParameterSource("surveyId", surveyId), QUESTION_MAPPER);
    }

    /** DM-12：改题干/必填/多选上限，<b>不含 type</b>（有答卷时题型锁定）。 */
    public int updateQuestionText(long id, String title, int isRequired, Integer maxChoice) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("title", title)
                .addValue("isRequired", isRequired)
                .addValue("maxChoice", maxChoice);
        return jdbc.update(SqlLoader.get(FILE, "updateQuestionText"), params);
    }

    /** §4.3 无答卷时允许改题型；{@code expectType} 作 CAS 条件，防止并发下把「刚有答卷的题」改掉。 */
    public int changeQuestionType(long id, int expectType, int newType, String title, int isRequired, Integer maxChoice) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("expectType", expectType)
                .addValue("type", newType)
                .addValue("title", title)
                .addValue("isRequired", isRequired)
                .addValue("maxChoice", maxChoice);
        return jdbc.update(SqlLoader.get(FILE, "changeQuestionType"), params);
    }

    /** §4.3 第二档：有答卷 → 题目逻辑删除（连带选项）。 */
    public int softDeleteQuestion(long id) {
        MapSqlParameterSource params = new MapSqlParameterSource("questionId", id);
        int rows = jdbc.update(SqlLoader.get(FILE, "softDeleteQuestion"), new MapSqlParameterSource("id", id));
        jdbc.update(SqlLoader.get(FILE, "softDeleteQuestionOptions"), params);
        return rows;
    }

    /** §4.3 第一/三档：无答卷 → 题目物理删除（先选项后题目）。 */
    public int hardDeleteQuestion(long id) {
        jdbc.update(SqlLoader.get(FILE, "hardDeleteQuestionOptions"), new MapSqlParameterSource("questionId", id));
        return jdbc.update(SqlLoader.get(FILE, "hardDeleteQuestion"), new MapSqlParameterSource("id", id));
    }

    /** §4.3：无答卷问卷里题型由选择题改为填空 → 只清残留选项（FK 顺序要求先删 option）。 */
    public int hardDeleteQuestionOptions(long questionId) {
        return jdbc.update(SqlLoader.get(FILE, "hardDeleteQuestionOptions"),
                new MapSqlParameterSource("questionId", questionId));
    }

    /** DM-11：当前 sort_order 序列（升序，含 id）。 */
    public List<Question> listQuestionOrder(long surveyId) {
        return jdbc.query(SqlLoader.get(FILE, "listQuestionOrder"),
                new MapSqlParameterSource("surveyId", surveyId), QUESTION_MAPPER);
    }

    /** DM-11：整批重排为 1..N（量级 ≤50，逐条 UPDATE，方案 §3 明确允许）。 */
    public void renumberQuestions(long surveyId, List<Long> orderedIds) {
        for (int index = 0; index < orderedIds.size(); index++) {
            MapSqlParameterSource params = new MapSqlParameterSource()
                    .addValue("id", orderedIds.get(index))
                    .addValue("sort", index + 1)
                    .addValue("surveyId", surveyId);
            jdbc.update(SqlLoader.get(FILE, "renumberQuestion"), params);
        }
    }

    /* ---------------- 选项 ---------------- */

    public List<QuestionOption> listOptions(Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return new ArrayList<>();
        }
        return jdbc.query(SqlLoader.get(FILE, "listOptionsAdmin"),
                new MapSqlParameterSource("questionIds", questionIds), OPTION_MAPPER);
    }

    public QuestionOption findOptionById(long id) {
        return jdbc.query(SqlLoader.get(FILE, "findOptionById"), new MapSqlParameterSource("id", id), OPTION_MAPPER)
                .stream().findFirst().orElse(null);
    }

    public int maxOptionSort(long questionId) {
        Integer max = jdbc.queryForObject(SqlLoader.get(FILE, "maxOptionSort"),
                new MapSqlParameterSource("questionId", questionId), Integer.class);
        return max == null ? 0 : max;
    }

    public long insertOption(long questionId, String content, int sortOrder) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("questionId", questionId)
                .addValue("content", content)
                .addValue("sortOrder", sortOrder);
        GeneratedKeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(SqlLoader.get(FILE, "insertOption"), params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("插入 question_option 未取回自增主键");
        }
        return key.longValue();
    }

    /** DM-12：有答卷时选项只允许改文案，本方法即该语义（SQL 里只有 content）。 */
    public int updateOptionContent(long id, String content) {
        return jdbc.update(SqlLoader.get(FILE, "updateOptionContent"),
                new MapSqlParameterSource().addValue("id", id).addValue("content", content));
    }

    public int softDeleteOption(long id) {
        return jdbc.update(SqlLoader.get(FILE, "softDeleteOption"), new MapSqlParameterSource("id", id));
    }

    public int hardDeleteOption(long id) {
        return jdbc.update(SqlLoader.get(FILE, "hardDeleteOption"), new MapSqlParameterSource("id", id));
    }

    public List<QuestionOption> listOptionOrder(long questionId) {
        return jdbc.query(SqlLoader.get(FILE, "listOptionOrder"),
                new MapSqlParameterSource("questionId", questionId), OPTION_MAPPER);
    }

    public void renumberOptions(long questionId, List<Long> orderedIds) {
        for (int index = 0; index < orderedIds.size(); index++) {
            MapSqlParameterSource params = new MapSqlParameterSource()
                    .addValue("id", orderedIds.get(index))
                    .addValue("sort", index + 1)
                    .addValue("questionId", questionId);
            jdbc.update(SqlLoader.get(FILE, "renumberOption"), params);
        }
    }

    /* ---------------- 内部 ---------------- */

    private static String filterSql(Map<String, Object> filters) {
        if (filters == null || filters.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Object> entry : filters.entrySet()) {
            String fragment = FILTERS.get(entry.getKey());
            if (fragment != null && entry.getValue() != null) {
                builder.append(fragment);
            }
        }
        return builder.toString();
    }

    private static MapSqlParameterSource buildParams(Map<String, Object> filters) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (filters != null) {
            for (Map.Entry<String, Object> entry : filters.entrySet()) {
                if (FILTERS.containsKey(entry.getKey()) && entry.getValue() != null) {
                    params.addValue(entry.getKey(), entry.getValue());
                }
            }
        }
        return params;
    }

    private static java.time.LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
