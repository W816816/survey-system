package com.survey.service;

import com.survey.common.AdminScope;
import com.survey.common.Constants;
import com.survey.mapper.StatMapper;
import com.survey.model.do_.AdminSurveyRow;
import com.survey.model.vo.StatOptionVO;
import com.survey.model.vo.StatQuestionVO;
import com.survey.model.vo.StatVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 问卷统计服务（方案 §4.9、§4.3、§6.2、§9 第 6 步；验收 DM-15）。
 *
 * <p>核心口径：
 * <ul>
 *   <li>权限与归属复用 {@link AdminSurveyService#require}：ADMIN 可查全部未删问卷，
 *       {@code /api/my-admin} 仅查自己创建的未删问卷，不存在/已逻辑删除/越权一律 40401；</li>
 *   <li>单选与多选占比分母均为该问卷的有效答卷数（{@code COUNT(DISTINCT answer_sheet.id)}，BR-12），
 *       多选题各选项占比之和可超过 100%；0 份答卷时占比为 0.0；</li>
 *   <li>填空题返回所有非空原文列表（排除 null / 纯空白），按提交时间倒序；</li>
 *   <li>逻辑删除还原（§4.3）：未删题/选项恒展示；已逻辑删除的题或选项，若有效答卷仍引用了其 id，
 *       须按原 id 还原其文案并标注「（已删除）」，数据照常计入。</li>
 * </ul>
 */
@Service
public class StatService {

    /** §4.3 统计页对已逻辑删除题目/选项的标注后缀。 */
    public static final String DELETED_SUFFIX = "（已删除）";

    private final AdminSurveyService surveyService;
    private final StatMapper statMapper;

    public StatService(AdminSurveyService surveyService, StatMapper statMapper) {
        this.surveyService = surveyService;
        this.statMapper = statMapper;
    }

    /**
     * DM-15 / FR-16：按题汇总问卷统计结果。
     */
    public StatVO surveyStat(AdminScope scope, long uid, long surveyId) {
        AdminSurveyRow survey = surveyService.require(scope, uid, surveyId);

        int sheetCount = statMapper.countSheets(surveyId);
        List<StatMapper.StatQuestionRow> allQuestions = statMapper.listQuestions(surveyId);

        Map<Long, Integer> optionCounts = sheetCount > 0
                ? statMapper.countOptionChoices(surveyId)
                : Collections.emptyMap();
        Map<Long, Integer> questionRespondents = sheetCount > 0
                ? statMapper.countQuestionRespondents(surveyId)
                : Collections.emptyMap();
        Map<Long, List<String>> textsByQuestion = sheetCount > 0
                ? statMapper.listTextAnswers(surveyId)
                : Collections.emptyMap();

        // 筛选出需要展示的题目：未删除的题全保留；已逻辑删除的题仅当有效答卷引用了它时还原。
        List<StatMapper.StatQuestionRow> includedQuestions = new ArrayList<>();
        List<Long> choiceQuestionIds = new ArrayList<>();
        for (StatMapper.StatQuestionRow q : allQuestions) {
            boolean deleted = q.getIsDeleted() == Constants.DELETED;
            int answered = questionRespondents.getOrDefault(q.getId(), 0);
            if (!deleted || answered > 0) {
                includedQuestions.add(q);
                if (Constants.isChoice(q.getType())) {
                    choiceQuestionIds.add(q.getId());
                }
            }
        }

        // 一次性拉取涉及选择题的全部选项（含已逻辑删除），按题分组避免 N+1。
        Map<Long, List<StatMapper.StatOptionRow>> optionsByQuestion = new LinkedHashMap<>();
        if (!choiceQuestionIds.isEmpty()) {
            for (StatMapper.StatOptionRow opt : statMapper.listOptions(choiceQuestionIds)) {
                optionsByQuestion.computeIfAbsent(opt.getQuestionId(), k -> new ArrayList<>()).add(opt);
            }
        }

        StatVO vo = new StatVO();
        vo.setSurveyId(survey.getId());
        vo.setTitle(survey.getTitle());
        vo.setDescription(survey.getDescription());
        vo.setStatus(survey.getStatus());
        vo.setStatusName(statusName(survey.getStatus()));
        vo.setSheetCount(sheetCount);

        for (StatMapper.StatQuestionRow q : includedQuestions) {
            boolean qDeleted = q.getIsDeleted() == Constants.DELETED;
            StatQuestionVO qvo = new StatQuestionVO();
            qvo.setQuestionId(q.getId());
            qvo.setType(q.getType());
            qvo.setTitle(qDeleted ? q.getTitle() + DELETED_SUFFIX : q.getTitle());
            qvo.setSortOrder(q.getSortOrder());
            qvo.setRequired(q.getIsRequired() == Constants.FLAG_YES);
            qvo.setDeleted(qDeleted);
            qvo.setAnsweredCount(questionRespondents.getOrDefault(q.getId(), 0));

            if (q.getType() == Constants.Q_TYPE_TEXT) {
                List<String> texts = textsByQuestion.getOrDefault(q.getId(), Collections.emptyList());
                qvo.setTexts(new ArrayList<>(texts));
            } else {
                List<StatMapper.StatOptionRow> opts = optionsByQuestion.getOrDefault(q.getId(), Collections.emptyList());
                for (StatMapper.StatOptionRow opt : opts) {
                    boolean optDeleted = opt.getIsDeleted() == Constants.DELETED;
                    int count = optionCounts.getOrDefault(opt.getId(), 0);
                    // 未删除选项恒展示；已逻辑删除选项仅当有效答卷仍引用它（count > 0）时还原并标注「（已删除）」。
                    if (optDeleted && count == 0) {
                        continue;
                    }
                    StatOptionVO ovo = new StatOptionVO();
                    ovo.setOptionId(opt.getId());
                    ovo.setContent(optDeleted ? opt.getContent() + DELETED_SUFFIX : opt.getContent());
                    ovo.setSortOrder(opt.getSortOrder());
                    ovo.setDeleted(optDeleted);
                    ovo.setCount(count);
                    ovo.setPercent(calcPercent(count, sheetCount));
                    qvo.getOptions().add(ovo);
                }
            }
            vo.getQuestions().add(qvo);
        }
        return vo;
    }

    /** 计算百分比（保留 1 位小数，分母 = 有效答卷数；0 份答卷恒为 0.0）。 */
    static double calcPercent(int count, int sheetCount) {
        if (sheetCount <= 0 || count <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(count)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(sheetCount), 1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static String statusName(int status) {
        if (status == Constants.SURVEY_DRAFT) {
            return "草稿";
        }
        if (status == Constants.SURVEY_PUBLISHED) {
            return "已发布";
        }
        if (status == Constants.SURVEY_CLOSED) {
            return "已关闭";
        }
        return "未知";
    }
}
