package com.survey.mapper;

import com.survey.common.SqlLoader;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionOption;
import com.survey.model.do_.Survey;
import com.survey.model.vo.SurveyVO;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 前台浏览的数据访问（方案 §2.2、§9 第 2 步）：只读，SQL 全在 resources/mapper/survey.sql。
 *
 * <p>与 UserMapper 同一套路：NamedParameterJdbcTemplate + 参数化，不引 ORM（§1.2）。
 */
@Repository
public class SurveyMapper {

    private static final String FILE = "survey.sql";

    private final NamedParameterJdbcTemplate jdbc;

    public SurveyMapper(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 列表行映射：sheet_id 为 LEFT JOIN 结果，游客或未提交时为 NULL（{@code rs.wasNull()} 判定）。
     */
    private static final RowMapper<SurveyVO> LIST_MAPPER = new RowMapper<SurveyVO>() {
        @Override
        public SurveyVO mapRow(ResultSet rs, int rowNum) throws SQLException {
            SurveyVO vo = new SurveyVO();
            vo.setId(rs.getLong("id"));
            vo.setTitle(rs.getString("title"));
            vo.setDescription(rs.getString("description"));
            vo.setQuestionCount(rs.getInt("question_count"));
            long sheetId = rs.getLong("sheet_id");
            boolean hasSheet = !rs.wasNull();
            vo.setSubmitted(hasSheet);
            vo.setSheetId(hasSheet ? sheetId : null);
            return vo;
        }
    };

    private static final RowMapper<Survey> SURVEY_MAPPER = new RowMapper<Survey>() {
        @Override
        public Survey mapRow(ResultSet rs, int rowNum) throws SQLException {
            Survey survey = new Survey();
            survey.setId(rs.getLong("id"));
            survey.setTitle(rs.getString("title"));
            survey.setDescription(rs.getString("description"));
            survey.setStatus(rs.getInt("status"));
            survey.setCreatorId(rs.getLong("creator_id"));
            Timestamp createTime = rs.getTimestamp("create_time");
            if (createTime != null) {
                survey.setCreateTime(createTime.toLocalDateTime());
            }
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

    /** FR-02/DM-02：已发布未删除的问卷分页，uid 为游客哨兵时 submitted 恒 false。 */
    public List<SurveyVO> listPublic(long uid, int limit, long offset) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("uid", uid)
                .addValue("limit", limit)
                .addValue("offset", offset);
        return jdbc.query(SqlLoader.get(FILE, "listPublic"), params, LIST_MAPPER);
    }

    /** 分页总数（与 listPublic 同过滤条件）。 */
    public long countPublic() {
        Long count = jdbc.queryForObject(SqlLoader.get(FILE, "countPublic"),
                new MapSqlParameterSource(), Long.class);
        return count == null ? 0L : count;
    }

    /** FR-03/BR-03：按 id 取已发布问卷，查不到返回 null（由 service 转 40401）。 */
    public Survey findPublicById(long id) {
        MapSqlParameterSource params = new MapSqlParameterSource("id", id);
        return jdbc.query(SqlLoader.get(FILE, "findPublicById"), params, SURVEY_MAPPER)
                .stream().findFirst().orElse(null);
    }

    /** FR-03/DM-03：某问卷的题目，按 sort_order 升序（逻辑删除的题已在 SQL 过滤）。 */
    public List<Question> listQuestions(long surveyId) {
        MapSqlParameterSource params = new MapSqlParameterSource("surveyId", surveyId);
        return jdbc.query(SqlLoader.get(FILE, "listQuestions"), params, QUESTION_MAPPER);
    }

    /** FR-03：一次取回多题的选项，避免逐题查询（IN 参数化）。 */
    public List<QuestionOption> listOptionsByQuestions(Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        MapSqlParameterSource params = new MapSqlParameterSource("questionIds", questionIds);
        return jdbc.query(SqlLoader.get(FILE, "listOptionsByQuestions"), params, OPTION_MAPPER);
    }

    /** DM-02/DM-03：本人对该问卷的答卷 id，无则 null。 */
    public Long findSheetId(long surveyId, long uid) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("surveyId", surveyId)
                .addValue("uid", uid);
        return jdbc.query(SqlLoader.get(FILE, "findSheetId"), params,
                        new RowMapper<Long>() {
                            @Override
                            public Long mapRow(ResultSet rs, int rowNum) throws SQLException {
                                return rs.getLong("id");
                            }
                        })
                .stream().findFirst().orElse(null);
    }

    /** 便于测试断言：DATETIME 读取辅助（与 UserMapper 一致）。 */
    public static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
