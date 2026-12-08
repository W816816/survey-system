package com.survey.service;

import com.survey.common.AnswerValidateException;
import com.survey.common.BizException;
import com.survey.common.Constants;
import com.survey.common.ErrorCode;
import com.survey.mapper.AnswerMapper;
import com.survey.mapper.SurveyMapper;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionOption;
import com.survey.model.do_.Survey;
import com.survey.model.dto.AnswerItemDTO;
import com.survey.model.dto.SubmitAnswerDTO;
import com.survey.model.vo.AnswerItemVO;
import com.survey.model.vo.AnswerOptionVO;
import com.survey.model.vo.MySheetVO;
import com.survey.model.vo.SheetDetailVO;
import com.survey.model.vo.SubmitAnswerVO;
import com.survey.model.vo.SurveyVO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 答卷提交与回看（方案 §6.1、§9 第 4 步；验收 DM-04 / DM-05 / DM-06、DM-07、M3）。
 *
 * <p>事务边界在 {@link #submit}（DM-06）：主表 + 明细要么全进要么全回滚；
 * 查重用 FOR UPDATE（DM-05），插入撞 uk_survey_user 时捕获 DuplicateKeyException 兜底。
 */
@Service
public class AnswerService {

    private final AnswerMapper answers;
    private final SurveyMapper surveys;

    public AnswerService(AnswerMapper answers, SurveyMapper surveys) {
        this.answers = answers;
        this.surveys = surveys;
    }

    /**
     * 提交答卷（登录态，DM-04~06）。
     *
     * <p>校验顺序按 DM-04：必填 → 选项归属 → 多选上限（每题内），全卷先整体校验再落库，
     * 失败抛 {@link AnswerValidateException} 带 questionId，前端按它滚动定位。
     */
    @Transactional
    public SubmitAnswerVO submit(long surveyId, long uid, SubmitAnswerDTO dto) {
        if (dto == null || dto.getAnswers() == null || dto.getAnswers().isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "答卷内容为空");
        }
        Survey survey = surveys.findPublicById(surveyId);
        if (survey == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "问卷不存在或未发布");
        }

        List<Question> questions = surveys.listQuestions(surveyId);
        Map<Long, Question> questionMap = new HashMap<>();
        Map<Long, List<Long>> optionsByQuestion = new HashMap<>();
        for (Question question : questions) {
            questionMap.put(question.getId(), question);
            optionsByQuestion.put(question.getId(), new ArrayList<>());
        }
        for (QuestionOption option : surveys.listOptionsByQuestions(questionMap.keySet())) {
            optionsByQuestion.get(option.getQuestionId()).add(option.getId());
        }

        validate(surveyId, dto.getAnswers(), questionMap, optionsByQuestion);

        // DM-05：先 FOR UPDATE 查重，命中即 40901；未命中仍可能撞 uk_survey_user（并发兜底）。
        if (answers.existsSheetForUpdate(surveyId, uid)) {
            throw new BizException(ErrorCode.ALREADY_SUBMITTED);
        }
        Integer durationSec = normalizeDuration(dto.getDurationSec());
        long sheetId;
        try {
            sheetId = answers.insertSheet(surveyId, uid, durationSec);
        } catch (DuplicateKeyException ex) {
            // uk_survey_user 兜底：事务回滚后统一转 40901（DM-05）
            throw new BizException(ErrorCode.ALREADY_SUBMITTED);
        }
        for (AnswerItemDTO item : dto.getAnswers()) {
            Question question = questionMap.get(item.getQuestionId());
            if (question.getType() == Constants.Q_TYPE_TEXT) {
                String text = normalizeText(question.getId(), item.getTextValue());
                // §4.5/BR-07：非必填留空不写明细行（必填为空已在 validate 挡下）
                if (!text.isEmpty()) {
                    answers.insertDetail(sheetId, question.getId(), null, text);
                }
            } else {
                for (Long optionId : dedupe(item.getOptionIds())) {
                    answers.insertDetail(sheetId, question.getId(), optionId, null);
                }
            }
        }
        return new SubmitAnswerVO(sheetId);
    }

    /**
     * DM-04 逐题校验（校验顺序固定，方便测试逐条对表）。
     * 必填 → 选项归属（查 question_option.question_id）→ 多选上限。
     */
    public void validate(long surveyId, List<AnswerItemDTO> items,
                         Map<Long, Question> questionMap, Map<Long, List<Long>> optionsByQuestion) {
        Set<Long> seen = new HashSet<>();
        for (int index = 0; index < items.size(); index++) {
            AnswerItemDTO item = items.get(index);
            if (item == null || item.getQuestionId() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "第 " + (index + 1) + " 题答案缺少 questionId");
            }
            if (!seen.add(item.getQuestionId())) {
                throw new AnswerValidateException(item.getQuestionId(),
                        "第 " + (index + 1) + " 题重复提交");
            }
            Question question = questionMap.get(item.getQuestionId());
            if (question == null) {
                throw new AnswerValidateException(item.getQuestionId(),
                        "第 " + (index + 1) + " 题不存在或已删除");
            }
            if (question.getType() == Constants.Q_TYPE_TEXT) {
                String text = normalizeText(question.getId(), item.getTextValue());
                if (question.getIsRequired() == Constants.FLAG_YES && text.isEmpty()) {
                    throw new AnswerValidateException(question.getId(), displayLabel(question) + "必填");
                }
                continue;
            }
            List<Long> chosen = item.getOptionIds() == null ? java.util.Collections.<Long>emptyList()
                    : item.getOptionIds().stream().filter(java.util.Objects::nonNull).distinct()
                            .collect(Collectors.toList());
            if (question.getIsRequired() == Constants.FLAG_YES && chosen.isEmpty()) {
                throw new AnswerValidateException(question.getId(), displayLabel(question) + "必填");
            }
            List<Long> validOptions = optionsByQuestion.getOrDefault(question.getId(),
                    java.util.Collections.<Long>emptyList());
            for (Long optionId : chosen) {
                if (!validOptions.contains(optionId)) {
                    throw new AnswerValidateException(question.getId(), displayLabel(question) + "选项不属于本题");
                }
            }
            if (question.getType() == Constants.Q_TYPE_SINGLE && chosen.size() > 1) {
                throw new AnswerValidateException(question.getId(), displayLabel(question) + "为单选，只能选 1 项");
            }
            if (question.getType() == Constants.Q_TYPE_MULTI && question.getMaxChoice() != null
                    && question.getMaxChoice() > 0 && chosen.size() > question.getMaxChoice()) {
                throw new AnswerValidateException(question.getId(),
                        displayLabel(question) + "最多选 " + question.getMaxChoice() + " 项");
            }
        }
        // 缺题按 sort_order 顺序找第一道必填题（「定位首错」按问卷呈现顺序，而不是提交数组顺序）
        questionMap.values().stream()
                .filter(question -> question.getIsRequired() == Constants.FLAG_YES)
                .filter(question -> !seen.contains(question.getId()))
                .sorted(java.util.Comparator.comparingInt(Question::getSortOrder))
                .findFirst()
                .ifPresent(question -> {
                    throw new AnswerValidateException(question.getId(), displayLabel(question) + "必填");
                });
    }

    /** 错误文案里的题号用问卷呈现序号（sort_order），与前端页面编号一致。 */
    private String displayLabel(Question question) {
        int sortOrder = question.getSortOrder();
        if (sortOrder <= 0) {
            return "题目";
        }
        return "第 " + sortOrder + " 题";
    }

    /** DM-07：我的答卷（只读，submit_time 倒序）。 */
    public List<MySheetVO> listMine(long uid) {
        return answers.listMine(uid);
    }

    /**
     * M3 单份答卷回看：登录且必须是本人，否则 404（不泄露存在性，§6.1）。
     * 历史答卷按题目与选项的当前行还原文案（含逻辑删除，§4.3）。
     */
    public SheetDetailVO sheetDetail(long sheetId, long uid) {
        AnswerMapper.SheetRow sheet = answers.findOwnedSheet(sheetId, uid);
        if (sheet == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "答卷不存在或无权查看");
        }
        Survey survey = answers.findSurveyAnyState(sheet.getSurveyId());
        if (survey == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "答卷不存在或无权查看");
        }
        SurveyVO head = new SurveyVO();
        head.setId(survey.getId());
        head.setTitle(survey.getTitle());
        head.setDescription(survey.getDescription());

        SheetDetailVO detail = new SheetDetailVO();
        detail.setSurvey(head);
        detail.setSheetId(sheet.getSheetId());
        detail.setSubmitTime(sheet.getSubmitTime() == null ? null
                : sheet.getSubmitTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        detail.setDurationSec(sheet.getDurationSec());

        List<Question> questions = answers.listSheetQuestions(sheet.getSurveyId());
        List<Long> questionIds = new ArrayList<>();
        for (Question question : questions) {
            questionIds.add(question.getId());
        }
        List<QuestionOption> options = answers.listSheetOptions(questionIds);
        Map<Long, List<QuestionOption>> optionsByQuestion = new LinkedHashMap<>();
        for (QuestionOption option : options) {
            optionsByQuestion.computeIfAbsent(option.getQuestionId(), key -> new ArrayList<>())
                    .add(option);
        }
        // 一次取回明细后按题分组：选项题收集命中的 option_id，填空题收集 text_value。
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
            detail.getAnswers().add(item);
        }
        return detail;
    }

    /** §4.5：填空按 Unicode 码点数校验 ≤500；空串归一为空。超长带 questionId 供前端定位。 */
    private String normalizeText(long questionId, String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.codePointCount(0, text.length()) > Constants.TEXT_ANSWER_MAX) {
            throw new AnswerValidateException(questionId,
                    "填空答案不能超过 " + Constants.TEXT_ANSWER_MAX + " 字");
        }
        return text;
    }

    /** 去重保序：重复选项只写一行（避免自己撞 uk_sheet_q_opt）。 */
    private List<Long> dedupe(List<Long> optionIds) {
        if (optionIds == null || optionIds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return optionIds.stream().filter(java.util.Objects::nonNull).distinct().collect(Collectors.toList());
    }

    /** §4.8：耗时 0~86400 秒才入库，否则存 NULL（不挡提交）。 */
    private Integer normalizeDuration(Integer durationSec) {
        if (durationSec == null || durationSec < 0 || durationSec > 86400) {
            return null;
        }
        return durationSec;
    }
}
