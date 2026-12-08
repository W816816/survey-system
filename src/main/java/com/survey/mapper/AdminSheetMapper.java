package com.survey.mapper;

import com.survey.common.SqlLoader;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionOption;
import com.survey.model.vo.AdminSheetVO;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端答卷数据访问（方案 §6.2 / §9 第 5 步；验收 DM-13）。
 *
 * <p>筛选条件是<b>白名单片段 + 命名参数</b>：前端传什么值都只进参数、不进 SQL 文本（DM-19）。
 * 明细与题目/选项的还原复用 {@code answer.sql}（第 4 步已交付的同一套只读 SQL），避免两套口径。
 */
@Repository
public class AdminSheetMapper {

    private static final String FILE = "admin_sheet.sql";
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final NamedParameterJdbcTemplate jdbc;

    public AdminSheetMapper(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<AdminSheetVO> ROW_MAPPER = new RowMapper<AdminSheetVO>() {
        @Override
        public AdminSheetVO mapRow(ResultSet rs, int rowNum) throws SQLException {
            AdminSheetVO vo = new AdminSheetVO();
            vo.setSheetId(rs.getLong("sheet_id"));
            vo.setSurveyId(rs.getLong("survey_id"));
            vo.setSurveyTitle(rs.getString("survey_title"));
            vo.setSubmitterId(rs.getLong("submitter_id"));
            vo.setSubmitterName(rs.getString("submitter_name"));
            Timestamp submitTime = rs.getTimestamp("submit_time");
            vo.setSubmitTime(submitTime == null ? null
                    : submitTime.toLocalDateTime().format(TIME_FORMAT));
            int duration = rs.getInt("duration_sec");
            vo.setDurationSec(rs.wasNull() ? null : duration);
            return vo;
        }
    };

    /**
     * 列表筛选条件（白名单片段）。
     *
     * @param surveyId 为 null 表示不限问卷（全量答卷）
     * @param from     提交时间下界（含），yyyy-MM-dd；为 null 不限
     * @param to       提交时间上界（含整日），yyyy-MM-dd；为 null 不限
     */
    public List<AdminSheetVO> list(Long surveyId, String from, String to, int limit, long offset) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder where = where(surveyId, from, to, params);
        String sql = SqlLoader.get(FILE, "listSheets") + where
                + " ORDER BY a.submit_time DESC, a.id DESC LIMIT :limit OFFSET :offset";
        params.addValue("limit", limit).addValue("offset", offset);
        return jdbc.query(sql, params, ROW_MAPPER);
    }

    public long count(Long surveyId, String from, String to) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = where(surveyId, from, to, params).toString();
        return jdbc.queryForObject(SqlLoader.get(FILE, "countSheets") + where, params, Long.class);
    }

    /** 筛选片段：集中在一处，list 与 count 共用，保证分页总数与列表口径一致。 */
    private StringBuilder where(Long surveyId, String from, String to, MapSqlParameterSource params) {
        StringBuilder where = new StringBuilder();
        if (surveyId != null) {
            where.append(" AND a.survey_id = :surveyId");
            params.addValue("surveyId", surveyId);
        }
        if (from != null && !from.isEmpty()) {
            where.append(" AND a.submit_time >= :from");
            params.addValue("from", from + " 00:00:00");
        }
        if (to != null && !to.isEmpty()) {
            where.append(" AND a.submit_time <= :to");
            params.addValue("to", to + " 23:59:59");
        }
        return where;
    }

    /** 详情头部；查不到返回 null（service 转 40401）。 */
    public AdminSheetVO findDetail(long sheetId) {
        return jdbc.query(SqlLoader.get(FILE, "findSheetDetail"),
                        new MapSqlParameterSource("sheetId", sheetId), ROW_MAPPER)
                .stream().findFirst().orElse(null);
    }

    /** 导出用：含历史答卷引用的逻辑删除题。 */
    public List<Question> listExportQuestions(long surveyId) {
        return jdbc.query(SqlLoader.get(FILE, "listSheetQuestionsForExport"),
                new MapSqlParameterSource("surveyId", surveyId), QUESTION_MAPPER);
    }

    /** 导出用：选项（含被历史答案引用的逻辑删除选项），按 sort_order。 */
    public Map<Long, List<QuestionOption>> listExportOptions(Collection<Long> questionIds) {
        Map<Long, List<QuestionOption>> grouped = new LinkedHashMap<>();
        if (questionIds.isEmpty()) {
            return grouped;
        }
        for (QuestionOption option : jdbc.query(SqlLoader.get(FILE, "listSheetOptionsForExport"),
                new MapSqlParameterSource("questionIds", questionIds), OPTION_MAPPER)) {
            grouped.computeIfAbsent(option.getQuestionId(), key -> new ArrayList<>()).add(option);
        }
        return grouped;
    }

    /** 导出用：一次取回整卷明细（sheet_id, question_id, option_id, text_value），按 sheet 分组。 */
    public Map<Long, Map<Long, List<Long>>> chosenBySheet(long surveyId) {
        Map<Long, Map<Long, List<Long>>> result = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                SqlLoader.get("answer.sql", "listChosenBySurvey"),
                new MapSqlParameterSource("surveyId", surveyId))) {
            long sheetId = ((Number) row.get("sheet_id")).longValue();
            long questionId = ((Number) row.get("question_id")).longValue();
            long optionId = ((Number) row.get("option_id")).longValue();
            result.computeIfAbsent(sheetId, key -> new LinkedHashMap<>())
                    .computeIfAbsent(questionId, key -> new ArrayList<>()).add(optionId);
        }
        return result;
    }

    /** 导出用：整卷填空题答案（sheet_id, question_id, text_value）。 */
    public Map<Long, Map<Long, String>> textBySheet(long surveyId) {
        Map<Long, Map<Long, String>> result = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                SqlLoader.get("answer.sql", "listTextBySurvey"),
                new MapSqlParameterSource("surveyId", surveyId))) {
            long sheetId = ((Number) row.get("sheet_id")).longValue();
            long questionId = ((Number) row.get("question_id")).longValue();
            Object text = row.get("text_value");
            result.computeIfAbsent(sheetId, key -> new LinkedHashMap<>())
                    .put(questionId, text == null ? "" : text.toString());
        }
        return result;
    }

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
}
