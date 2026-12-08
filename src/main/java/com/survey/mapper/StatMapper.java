package com.survey.mapper;

import com.survey.common.SqlLoader;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 问卷统计数据访问（方案 §4.9、§6.2、§9 第 6 步；验收 DM-15）。
 *
 * <p>SQL 全部集中在 resources/mapper/stat.sql，参数化（DM-19）。
 * 统计需按 §4.3 还原被逻辑删除但仍有有效答卷引用的题目与选项，因此这里专门读取含 {@code is_deleted} 列的快照。
 */
@Repository
public class StatMapper {

    private static final String FILE = "stat.sql";

    private final NamedParameterJdbcTemplate jdbc;

    public StatMapper(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<StatQuestionRow> QUESTION_MAPPER = new RowMapper<StatQuestionRow>() {
        @Override
        public StatQuestionRow mapRow(ResultSet rs, int rowNum) throws SQLException {
            StatQuestionRow row = new StatQuestionRow();
            row.id = rs.getLong("id");
            row.surveyId = rs.getLong("survey_id");
            row.type = rs.getInt("type");
            row.title = rs.getString("title");
            row.isRequired = rs.getInt("is_required");
            row.sortOrder = rs.getInt("sort_order");
            int maxChoice = rs.getInt("max_choice");
            row.maxChoice = rs.wasNull() ? null : maxChoice;
            row.isDeleted = rs.getInt("is_deleted");
            return row;
        }
    };

    private static final RowMapper<StatOptionRow> OPTION_MAPPER = new RowMapper<StatOptionRow>() {
        @Override
        public StatOptionRow mapRow(ResultSet rs, int rowNum) throws SQLException {
            StatOptionRow row = new StatOptionRow();
            row.id = rs.getLong("id");
            row.questionId = rs.getLong("question_id");
            row.content = rs.getString("content");
            row.sortOrder = rs.getInt("sort_order");
            row.isDeleted = rs.getInt("is_deleted");
            return row;
        }
    };

    /** §4.9 / BR-12：有效答卷数（作为选项占比的分母）。 */
    public int countSheets(long surveyId) {
        Integer count = jdbc.queryForObject(SqlLoader.get(FILE, "countSheets"),
                new MapSqlParameterSource("surveyId", surveyId), Integer.class);
        return count == null ? 0 : count;
    }

    /** 读取整卷全部题目（含逻辑删除），由 Service 决定是否还原。 */
    public List<StatQuestionRow> listQuestions(long surveyId) {
        return jdbc.query(SqlLoader.get(FILE, "listStatQuestions"),
                new MapSqlParameterSource("surveyId", surveyId), QUESTION_MAPPER);
    }

    /** 一次读取全部选项（含逻辑删除，避免 N+1）。 */
    public List<StatOptionRow> listOptions(Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return Collections.emptyList();
        }
        return jdbc.query(SqlLoader.get(FILE, "listStatOptions"),
                new MapSqlParameterSource("questionIds", questionIds), OPTION_MAPPER);
    }

    /** 按选项汇总有效答卷人数：返回 optionId -> chosenCount（COUNT(DISTINCT sheet_id)）。 */
    public Map<Long, Integer> countOptionChoices(long surveyId) {
        Map<Long, Integer> counts = new HashMap<>();
        jdbc.query(SqlLoader.get(FILE, "countOptionChoices"),
                new MapSqlParameterSource("surveyId", surveyId),
                rs -> {
                    counts.put(rs.getLong("option_id"), rs.getInt("chosen_count"));
                });
        return counts;
    }

    /** 按题汇总有效作答答卷人数：返回 questionId -> respondentCount。 */
    public Map<Long, Integer> countQuestionRespondents(long surveyId) {
        Map<Long, Integer> counts = new HashMap<>();
        jdbc.query(SqlLoader.get(FILE, "countQuestionRespondents"),
                new MapSqlParameterSource("surveyId", surveyId),
                rs -> {
                    counts.put(rs.getLong("question_id"), rs.getInt("respondent_count"));
                });
        return counts;
    }

    /** 填空题有效原文列表：返回 questionId -> texts（按提交时间倒序）。 */
    public Map<Long, List<String>> listTextAnswers(long surveyId) {
        Map<Long, List<String>> textsByQuestion = new LinkedHashMap<>();
        jdbc.query(SqlLoader.get(FILE, "listTextAnswers"),
                new MapSqlParameterSource("surveyId", surveyId),
                rs -> {
                    long questionId = rs.getLong("question_id");
                    String textValue = rs.getString("text_value");
                    if (textValue != null && !textValue.trim().isEmpty()) {
                        textsByQuestion.computeIfAbsent(questionId, k -> new ArrayList<>()).add(textValue);
                    }
                });
        return textsByQuestion;
    }

    /** 带 is_deleted 标记的题目行（仅统计还原用）。 */
    public static final class StatQuestionRow {
        private long id;
        private long surveyId;
        private int type;
        private String title;
        private int isRequired;
        private int sortOrder;
        private Integer maxChoice;
        private int isDeleted;

        public long getId() {
            return id;
        }

        public long getSurveyId() {
            return surveyId;
        }

        public int getType() {
            return type;
        }

        public String getTitle() {
            return title;
        }

        public int getIsRequired() {
            return isRequired;
        }

        public int getSortOrder() {
            return sortOrder;
        }

        public Integer getMaxChoice() {
            return maxChoice;
        }

        public int getIsDeleted() {
            return isDeleted;
        }
    }

    /** 带 is_deleted 标记的选项行（仅统计还原用）。 */
    public static final class StatOptionRow {
        private long id;
        private long questionId;
        private String content;
        private int sortOrder;
        private int isDeleted;

        public long getId() {
            return id;
        }

        public long getQuestionId() {
            return questionId;
        }

        public String getContent() {
            return content;
        }

        public int getSortOrder() {
            return sortOrder;
        }

        public int getIsDeleted() {
            return isDeleted;
        }
    }
}
