package com.survey.service;

import com.survey.common.AdminScope;
import com.survey.common.BizException;
import com.survey.common.Constants;
import com.survey.common.ErrorCode;
import com.survey.mapper.AdminSheetMapper;
import com.survey.mapper.AnswerMapper;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionOption;
import com.survey.model.do_.Survey;
import com.survey.model.vo.AdminSheetDetailVO;
import com.survey.model.vo.AdminSheetVO;
import com.survey.model.vo.AnswerItemVO;
import com.survey.model.vo.AnswerOptionVO;
import com.survey.model.vo.PageVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 管理端答卷查看（方案 §6.2 / §9 第 5 步；验收 DM-13）。
 *
 * <p>范围与 {@link AdminSurveyService} 同口径：{@code /api/admin/**} 看全部；{@code /api/my-admin/**}
 * 只能看自己创建的问卷的答卷，越界一律 40401（不确认存在性，DM-17）。
 */
@Service
public class AdminSheetService {

    private final AdminSheetMapper sheets;
    private final AnswerMapper answers;
    private final AdminSurveyService surveyService;

    public AdminSheetService(AdminSheetMapper sheets, AnswerMapper answers,
                             AdminSurveyService surveyService) {
        this.sheets = sheets;
        this.answers = answers;
        this.surveyService = surveyService;
    }

    /** DM-13：答卷分页列表，可按问卷与提交日期（含当日）筛选。 */
    public PageVO<AdminSheetVO> list(AdminScope scope, long uid, Long surveyId, String from, String to,
                                     int page, int size) {
        if (surveyId != null) {
            // 归属校验：MINE 越权 → 40401；ADMIN 只校验存在
            surveyService.require(scope, uid, surveyId);
        } else if (scope == AdminScope.MINE) {
            // MINE 不传 surveyId 时不能放开全量，按「只能看自己的」语义拒绝
            throw new BizException(ErrorCode.BAD_REQUEST, "请指定问卷后再查看答卷");
        }
        int safePage = page < 1 ? Constants.DEFAULT_PAGE : page;
        int safeSize = size < 1 || size > Constants.MAX_SIZE ? Constants.DEFAULT_SIZE : size;
        String safeFrom = normalizeDate(from);
        String safeTo = normalizeDate(to);
        long total = sheets.count(surveyId, safeFrom, safeTo);
        List<AdminSheetVO> list = total == 0 ? new ArrayList<>()
                : sheets.list(surveyId, safeFrom, safeTo, safeSize, (safePage - 1) * (long) safeSize);
        return new PageVO<>(list, total, safePage, safeSize);
    }

    /** DM-13：答卷详情，按 question.sort_order + option.sort_order 还原文案（含逻辑删除的行）。 */
    public AdminSheetDetailVO detail(AdminScope scope, long uid, long sheetId) {
        AdminSheetVO head = sheets.findDetail(sheetId);
        if (head == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "答卷不存在");
        }
        surveyService.require(scope, uid, head.getSurveyId());

        AdminSheetDetailVO detail = new AdminSheetDetailVO();
        detail.setSheetId(head.getSheetId());
        detail.setSurveyId(head.getSurveyId());
        detail.setSurveyTitle(head.getSurveyTitle());
        detail.setSubmitterId(head.getSubmitterId());
        detail.setSubmitterName(head.getSubmitterName());
        detail.setSubmitTime(head.getSubmitTime());
        detail.setDurationSec(head.getDurationSec());
        detail.setAnswers(answers(head.getSurveyId(), sheetId));
        return detail;
    }

    /** 还原本人/管理端共用的答题结构（与第 4 步 M3 同一套只读 SQL，口径一致）。 */
    List<AnswerItemVO> answers(long surveyId, long sheetId) {
        List<Question> questions = answers.listSheetQuestions(surveyId);
        List<Long> questionIds = new ArrayList<>();
        for (Question question : questions) {
            questionIds.add(question.getId());
        }
        Map<Long, List<QuestionOption>> optionsByQuestion = new LinkedHashMap<>();
        for (QuestionOption option : answers.listSheetOptions(questionIds)) {
            optionsByQuestion.computeIfAbsent(option.getQuestionId(), key -> new ArrayList<>()).add(option);
        }
        Map<Long, Set<Long>> chosenByQuestion = new HashMap<>();
        Map<Long, String> textByQuestion = new HashMap<>();
        for (Map<String, Object> row : answers.listDetails(sheetId)) {
            long questionId = ((Number) row.get("question_id")).longValue();
            Object optionId = row.get("option_id");
            if (optionId != null) {
                chosenByQuestion.computeIfAbsent(questionId, key -> new HashSet<>())
                        .add(((Number) optionId).longValue());
            } else {
                Object text = row.get("text_value");
                textByQuestion.put(questionId, text == null ? "" : text.toString());
            }
        }
        List<AnswerItemVO> result = new ArrayList<>();
        for (Question question : questions) {
            AnswerItemVO item = new AnswerItemVO();
            item.setQuestionId(question.getId());
            item.setType(question.getType());
            item.setTitle(question.getTitle());
            item.setSortOrder(question.getSortOrder());
            item.setRequired(question.getIsRequired() == Constants.FLAG_YES);
            if (question.getType() == Constants.Q_TYPE_TEXT) {
                item.setTextValue(textByQuestion.getOrDefault(question.getId(), ""));
            } else {
                Set<Long> chosen = chosenByQuestion.getOrDefault(question.getId(),
                        java.util.Collections.<Long>emptySet());
                for (QuestionOption option : optionsByQuestion.getOrDefault(question.getId(),
                        java.util.Collections.<QuestionOption>emptyList())) {
                    item.getOptions().add(new AnswerOptionVO(option.getId(), option.getContent(),
                            chosen.contains(option.getId())));
                }
            }
            result.add(item);
        }
        return result;
    }

    /** 日期参数校验：必须是真实存在的 yyyy-MM-dd（2026-02-31 这类语法合法但日历非法的也挡下）。 */
    private String normalizeDate(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String value = raw.trim();
        if (!value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期格式应为 yyyy-MM-dd");
        }
        try {
            // 走一次真实日历解析：不合法日期在拼进 SQL 前就转 40001，避免 MySQL 抛 50000
            java.time.LocalDate.parse(value);
        } catch (java.time.format.DateTimeParseException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "日期不存在：" + value);
        }
        return value;
    }
}
