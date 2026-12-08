package com.survey.mapper;

import com.survey.common.SqlLoader;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionOption;
import com.survey.model.do_.Survey;
import com.survey.model.vo.MySheetVO;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 答卷数据访问（方案 §6.1、§9 第 4 步；验收 DM-04~DM-07 + M3 回看）。
 *
 * <p>SQL 全部集中在 resources/mapper/answer.sql，参数化（DM-19）；与既有 Mapper 同套路。
 */
@Repository
public class AnswerMapper {

    private static final String FILE = "answer.sql";
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final NamedParameterJdbcTemplate jdbc;

    public AnswerMapper(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<MySheetVO> MINE_MAPPER = new RowMapper<MySheetVO>() {
        @Override
        public MySheetVO mapRow(ResultSet rs, int rowNum) throws SQLException {
            MySheetVO vo = new MySheetVO();
            vo.setSheetId(rs.getLong("sheet_id"));
            vo.setSurveyTitle(rs.getString("survey_title"));
            Timestamp submitTime = rs.getTimestamp("submit_time");
            vo.setSubmitTime(submitTime == null ? null
                    : submitTime.toLocalDateTime().format(TIME_FORMAT));
            int duration = rs.getInt("duration_sec");
            vo.setDurationSec(rs.wasNull() ? null : duration);
            return vo;
        }
    };

    private static final RowMapper<SheetRow> SHEET_MAPPER = new RowMapper<SheetRow>() {
        @Override
        public SheetRow mapRow(ResultSet rs, int rowNum) throws SQLException {
            SheetRow row = new SheetRow();
            row.sheetId = rs.getLong("id");
            row.surveyId = rs.getLong("survey_id");
            row.userId = rs.getLong("user_id");
            Timestamp submitTime = rs.getTimestamp("submit_time");
            row.submitTime = submitTime == null ? null : submitTime.toLocalDateTime();
            int duration = rs.getInt("duration_sec");
            row.durationSec = rs.wasNull() ? null : duration;
            return row;
        }
    };

    private static final RowMapper<Survey> SURVEY_MAPPER = new RowMapper<Survey>() {
        @Override
        public Survey mapRow(ResultSet rs, int rowNum) throws SQLException {
            Survey survey = new Survey();
            survey.setId(rs.getLong("id"));
            survey.setTitle(rs.getString("title"));
            survey.setDescription(rs.getString("description"));
            return survey;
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

    /** DM-05：事务内 FOR UPDATE 查重；有行即已提交过。 */
    public boolean existsSheetForUpdate(long surveyId, long uid) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("surveyId", surveyId)
                .addValue("uid", uid);
        return !jdbc.queryForList(SqlLoader.get(FILE, "findSheetForUpdate"), params, Long.class).isEmpty();
    }

    /** DM-06：插入主表并回自增 id（与明细同一事务）。 */
    public long insertSheet(long surveyId, long uid, Integer durationSec) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("surveyId", surveyId)
                .addValue("uid", uid)
                .addValue("durationSec", durationSec);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(SqlLoader.get(FILE, "insertSheet"), params, keyHolder, new String[]{"id"});
        if (keyHolder.getKey() == null) {
            throw new IllegalStateException("插入 answer_sheet 未取回自增主键");
        }
        return keyHolder.getKey().longValue();
    }

    /** DM-06：插入一条明细。多选题逐选项插入（需求书 §7「多选一题多行」）。 */
    public void insertDetail(long sheetId, long questionId, Long optionId, String textValue) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("sheetId", sheetId)
                .addValue("questionId", questionId)
                .addValue("optionId", optionId)
                .addValue("textValue", textValue);
        jdbc.update(SqlLoader.get(FILE, "insertDetail"), params);
    }

    /** DM-07：我的答卷，submit_time 倒序（相同时间按 id 倒序，保证顺序稳定）。 */
    public List<MySheetVO> listMine(long uid) {
        return jdbc.query(SqlLoader.get(FILE, "listMine"),
                new MapSqlParameterSource("uid", uid), MINE_MAPPER);
    }

    /** M3 回看：只取本人答卷，查不到返回 null（service 转 404）。 */
    public SheetRow findOwnedSheet(long sheetId, long uid) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("sheetId", sheetId)
                .addValue("uid", uid);
        return jdbc.query(SqlLoader.get(FILE, "findOwnedSheet"), params, SHEET_MAPPER)
                .stream().findFirst().orElse(null);
    }

    /** 回看：答卷明细行（question_id + option_id + text_value）。 */
    public List<Map<String, Object>> listDetails(long sheetId) {
        return jdbc.queryForList(SqlLoader.get(FILE, "listDetailsBySheet"),
                new MapSqlParameterSource("sheetId", sheetId));
    }

    /** 回看还原文案：问卷本身不看 is_deleted（历史可追溯）。 */
    public Survey findSurveyAnyState(long surveyId) {
        return jdbc.query(SqlLoader.get(FILE, "findSurveyAnyState"),
                new MapSqlParameterSource("id", surveyId), SURVEY_MAPPER)
                .stream().findFirst().orElse(null);
    }

    /** 回看还原题目：包含逻辑删除的题（is_deleted=1 也还原，§4.3）。 */
    public List<Question> listSheetQuestions(long surveyId) {
        return jdbc.query(SqlLoader.get(FILE, "listSheetQuestions"),
                new MapSqlParameterSource("surveyId", surveyId), QUESTION_MAPPER);
    }

    /** 回看还原选项：包含逻辑删除的选项。 */
    public List<QuestionOption> listSheetOptions(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return jdbc.query(SqlLoader.get(FILE, "listSheetOptions"),
                new MapSqlParameterSource("questionIds", questionIds), OPTION_MAPPER);
    }

    /** answer_sheet 行的最小形状（回看用）。 */
    public static final class SheetRow {
        private long sheetId;
        private long surveyId;
        private long userId;
        private LocalDateTime submitTime;
        private Integer durationSec;

        public long getSheetId() {
            return sheetId;
        }

        public long getSurveyId() {
            return surveyId;
        }

        public long getUserId() {
            return userId;
        }

        public LocalDateTime getSubmitTime() {
            return submitTime;
        }

        public Integer getDurationSec() {
            return durationSec;
        }
    }
}
