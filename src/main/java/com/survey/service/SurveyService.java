package com.survey.service;

import com.survey.common.Constants;
import com.survey.common.BizException;
import com.survey.common.ErrorCode;
import com.survey.mapper.SurveyMapper;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionOption;
import com.survey.model.do_.Survey;
import com.survey.model.vo.AnswerPageVO;
import com.survey.model.vo.OptionVO;
import com.survey.model.vo.PageVO;
import com.survey.model.vo.QuestionVO;
import com.survey.model.vo.SurveyVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 前台问卷浏览（方案 §6.1、§9 第 2 步；验收 DM-02 / DM-03）。
 *
 * <p>口径：
 * <ul>
 *   <li>只呈现 status=1 且 is_deleted=0 的问卷（FR-02、BR-03），草稿/已关闭/已删除一律 40401，
 *       不用 403 —— 避免泄露「该问卷存在」这一信息；</li>
 *   <li>游客（未登录）可浏览列表与详情（需求书 §2.1、方案 §8.2a），以 {@link Constants#GUEST_UID}
 *       作哨兵 uid 参与查询，submitted 恒为 false；作答由第 4 步接口出 401 兜住；</li>
 *   <li>题目按 sort_order 升序、选项同样升序（FR-03、DM-03），逻辑删除的题/选项已在 SQL 过滤（§4.3）。</li>
 * </ul>
 */
@Service
public class SurveyService {

    private final SurveyMapper surveys;

    public SurveyService(SurveyMapper surveys) {
        this.surveys = surveys;
    }

    /**
     * FR-02/DM-02：已发布问卷分页列表。
     *
     * @param page 1 起；非法值按默认处理（不报错，列表接口宽容）
     * @param size 每页条数，上限 {@link Constants#MAX_SIZE}
     * @param uid  登录用户 uid；游客传 {@link Constants#GUEST_UID}
     */
    public PageVO<SurveyVO> listPublic(int page, int size, long uid) {
        int safePage = page < 1 ? Constants.DEFAULT_PAGE : page;
        int safeSize = size < 1 || size > Constants.MAX_SIZE ? Constants.DEFAULT_SIZE : size;
        long total = surveys.countPublic();
        List<SurveyVO> list = total == 0
                ? new ArrayList<>()
                : surveys.listPublic(uid, safeSize, (safePage - 1) * (long) safeSize);
        return new PageVO<>(list, total, safePage, safeSize);
    }

    /**
     * FR-03/DM-03：问卷详情（含题目与选项）。
     *
     * @throws BizException 40401 问卷不存在、未发布或已删除（BR-03）
     */
    public AnswerPageVO detail(long surveyId, long uid) {
        Survey survey = surveys.findPublicById(surveyId);
        if (survey == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "问卷不存在或未发布");
        }
        SurveyVO head = new SurveyVO();
        head.setId(survey.getId());
        head.setTitle(survey.getTitle());
        head.setDescription(survey.getDescription());

        List<Question> questions = surveys.listQuestions(surveyId);
        head.setQuestionCount(questions.size());

        AnswerPageVO page = new AnswerPageVO();
        page.setSurvey(head);
        page.setQuestions(assemble(questions));

        // 游客不必查答卷（哨兵 uid 也查不到），直接跳过一次查询
        Long sheetId = uid == Constants.GUEST_UID ? null : surveys.findSheetId(surveyId, uid);
        page.setSheetId(sheetId);
        page.setSubmitted(sheetId != null);
        // findPublicById 只放行 status=1，因此本步 closed 恒为 false；
        // 字段先行落地，第 4 步提交校验按 BR-11 判「已关闭不可作答」时复用同一语义。
        page.setClosed(survey.getStatus() != Constants.SURVEY_PUBLISHED);
        return page;
    }

    /** 选项一次取回后按题分组装配，保持 SQL 的 sort_order 顺序（避免 N+1 查询）。 */
    private List<QuestionVO> assemble(List<Question> questions) {
        List<QuestionVO> result = new ArrayList<>();
        if (questions.isEmpty()) {
            return result;
        }
        List<Long> ids = new ArrayList<>();
        for (Question question : questions) {
            ids.add(question.getId());
        }
        Map<Long, List<OptionVO>> grouped = new LinkedHashMap<>();
        for (QuestionOption option : surveys.listOptionsByQuestions(ids)) {
            grouped.computeIfAbsent(option.getQuestionId(), key -> new ArrayList<>())
                    .add(new OptionVO(option.getId(), option.getContent()));
        }
        for (Question question : questions) {
            QuestionVO vo = new QuestionVO();
            vo.setId(question.getId());
            vo.setType(question.getType());
            vo.setTitle(question.getTitle());
            vo.setRequired(question.getIsRequired() == Constants.FLAG_YES);
            vo.setSortOrder(question.getSortOrder());
            vo.setMaxChoice(question.getMaxChoice());
            List<OptionVO> options = grouped.get(question.getId());
            vo.setOptions(options == null ? new ArrayList<>() : options);
            result.add(vo);
        }
        return result;
    }
}
