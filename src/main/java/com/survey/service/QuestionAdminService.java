package com.survey.service;

import com.survey.common.AdminScope;
import com.survey.common.BizException;
import com.survey.common.Constants;
import com.survey.common.ErrorCode;
import com.survey.mapper.AdminSurveyMapper;
import com.survey.model.do_.AdminSurveyRow;
import com.survey.model.do_.Question;
import com.survey.model.do_.QuestionOption;
import com.survey.model.dto.OptionFormDTO;
import com.survey.model.dto.QuestionFormDTO;
import com.survey.model.dto.QuestionUpdateDTO;
import com.survey.model.vo.OptionVO;
import com.survey.model.vo.QuestionVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 管理端题目 / 选项读写（方案 §6.2、§9 第 3 步；验收 DM-11 / DM-12，口径 §4.3）。
 *
 * <p>H1 修订：「题目能不能改」由两个<b>各自独立</b>的条件决定，此前只看答卷数（已发布但还没人答卷的卷
 * 能被改成 1 个选项的选择题、甚至删到 0 题，绕过 DM-09 的发布校验）：
 * <ul>
 *   <li><b>状态锁</b> {@code statusLocked}（问卷已离开草稿）：需求书 §4.3 状态机写明「已发布：题目锁定」。
 *       锁定即题目集合不可变——加题 / 加选项 / 移序 / 改题型一律拒绝，删除只能逻辑删除；
 *       题干与选项文案照常可改（DM-12）。</li>
 *   <li><b>删除方式</b> {@code locked} = 状态锁 ∪ 已有答卷：FR-12/BR-10 禁止物理删除被答卷引用的行，
 *       所以有答卷时（哪怕是并发提交过的草稿）也只能逻辑删除；<b>仍是草稿且无答卷</b>才允许物理删除。</li>
 * </ul>
 *
 * <p>方案 §4.3 表里「任何状态 | 无答卷 | 可物理删除」一档与需求书状态机冲突，本实现按需求书收紧
 * （已发布/已关闭即使无答卷也不物理删）。文档对齐另走修订线，本类不动 docs/技术方案.md。
 *
 * <p>任何题目/选项操作都要先经问卷取到归属（DM-17 的 /my-admin 部分）：can_publish 用户碰别人的题 → 40401。
 */
@Service
public class QuestionAdminService {

    private final AdminSurveyMapper surveys;
    private final AdminSurveyService surveyService;

    public QuestionAdminService(AdminSurveyMapper surveys, AdminSurveyService surveyService) {
        this.surveys = surveys;
        this.surveyService = surveyService;
    }

    /* ---------------- 查询 ---------------- */

    /** FR-07/DM-12：管理端题目列表（含选项与 sort_order），供 SurveyEdit / QuestionEdit 页渲染。 */
    public List<QuestionVO> listQuestions(AdminScope scope, long uid, long surveyId) {
        surveyService.require(scope, uid, surveyId);
        List<Question> questions = surveys.listQuestions(surveyId);
        List<QuestionVO> result = new ArrayList<>();
        if (questions.isEmpty()) {
            return result;
        }
        List<Long> ids = new ArrayList<>();
        for (Question question : questions) {
            ids.add(question.getId());
        }
        List<QuestionOption> options = surveys.listOptions(ids);
        for (Question question : questions) {
            QuestionVO vo = toVO(question);
            for (QuestionOption option : options) {
                if (option.getQuestionId() == question.getId()) {
                    vo.getOptions().add(new OptionVO(option.getId(), option.getContent()));
                }
            }
            result.add(vo);
        }
        return result;
    }

    /* ---------------- DM-11：批量加题 ---------------- */

    /**
     * FR-10/DM-11：一次提交多道题，<b>单事务</b>批量插入，sort_order 从当前最大值递增分配。
     *
     * <p>事务的意义在于「要么全进要么全不进」：中途某道题校验失败时，前面已插的题必须回滚，
     * 否则卷里会留下半批题目、序号也断号。测试用例 {@code batchAdd_isTransactional} 就打在这里。
     *
     * @return 新建题目的 id（按提交顺序）
     */
    @Transactional
    public List<Long> batchAdd(AdminScope scope, long uid, long surveyId, List<QuestionFormDTO> forms) {
        AdminSurveyRow survey = surveyService.require(scope, uid, surveyId);
        requireStructureEditable(survey);
        if (forms == null || forms.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "至少提交 1 道题目");
        }
        if (forms.size() > Constants.MAX_QUESTIONS_PER_ADD) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "单次最多添加 " + Constants.MAX_QUESTIONS_PER_ADD + " 道题目");
        }
        // 先整体校验再落库：避免「前 3 道已插入、第 4 道才发现非法」这种靠回滚兜底的写法
        for (int index = 0; index < forms.size(); index++) {
            validateForm(forms.get(index), "第 " + (index + 1) + " 道题");
        }
        int sort = surveys.maxQuestionSort(surveyId);
        List<Long> created = new ArrayList<>();
        for (QuestionFormDTO form : forms) {
            Question question = new Question();
            question.setSurveyId(surveyId);
            question.setType(form.getType());
            question.setTitle(form.getTitle().trim());
            question.setIsRequired(Boolean.TRUE.equals(form.getRequired())
                    ? Constants.FLAG_YES : Constants.FLAG_NO);
            question.setMaxChoice(normalizeMaxChoice(form.getType(), form.getMaxChoice(), optionCount(form)));
            question.setSortOrder(++sort);
            long questionId = surveys.insertQuestion(question);
            created.add(questionId);
            if (Constants.isChoice(form.getType())) {
                int optionSort = 0;
                for (String content : form.getOptions()) {
                    surveys.insertOption(questionId, requireOptionContent(content), ++optionSort);
                }
            }
        }
        return created;
    }

    /* ---------------- DM-11：排序 ---------------- */

    /**
     * FR-11/DM-11：上移/下移。先在内存里交换相邻两项，再<b>整批重排为 1..N</b>——
     * 重排而不是只改两行，是为了消掉历史遗留的空号（DM-11「整批重排无空号」）。
     */
    @Transactional
    public List<QuestionVO> move(AdminScope scope, long uid, long questionId, String dir) {
        Target target = requireQuestion(scope, uid, questionId);
        requireStructureEditable(target.survey);
        if (!Constants.MOVE_UP.equals(dir) && !Constants.MOVE_DOWN.equals(dir)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "dir 只能是 up 或 down");
        }
        List<Question> ordered = surveys.listQuestionOrder(target.survey.getId());
        int index = indexOf(ordered, questionId);
        int swapWith = Constants.MOVE_UP.equals(dir) ? index - 1 : index + 1;
        if (swapWith < 0 || swapWith >= ordered.size()) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    (Constants.MOVE_UP.equals(dir) ? "已是第一题" : "已是最后一题") + "，无法"
                            + (Constants.MOVE_UP.equals(dir) ? "上移" : "下移"));
        }
        List<Question> swapped = new ArrayList<>(ordered);
        Question hold = swapped.get(index);
        swapped.set(index, swapped.get(swapWith));
        swapped.set(swapWith, hold);
        renumber(target.survey.getId(), swapped);
        return listQuestions(scope, uid, target.survey.getId());
    }

    /** 批量重排：逐条 UPDATE（课程作业量级 ≤50 题，方案 §3 明确允许逐条）。 */
    private void renumber(long surveyId, List<Question> ordered) {
        List<Long> ids = new ArrayList<>();
        for (Question question : ordered) {
            ids.add(question.getId());
        }
        surveys.renumberQuestions(surveyId, ids);
    }

    /* ---------------- DM-12：改题 ---------------- */

    /**
     * DM-12/FR-12：改题干、必填位、多选上限；<b>有答卷时题型锁定</b>（提交不同 type → 40001）。
     */
    public List<QuestionVO> update(AdminScope scope, long uid, long questionId, QuestionUpdateDTO form) {
        Target target = requireQuestion(scope, uid, questionId);
        if (form == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        }
        String title = requireQuestionTitle(form.getTitle());
        int isRequired = Boolean.TRUE.equals(form.getRequired()) ? Constants.FLAG_YES : Constants.FLAG_NO;
        int currentOptionCount = surveys.listOptions(java.util.Collections.singletonList(questionId)).size();
        Integer maxChoice = normalizeMaxChoice(target.question.getType(), form.getMaxChoice(), currentOptionCount);

        Integer requestedType = form.getType();
        boolean typeChanged = requestedType != null && requestedType != target.question.getType();
        if (typeChanged) {
            int newType = requestedType;
            if (!isQuestionType(newType)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "题型只能是 1 单选 / 2 多选 / 3 填空");
            }
            if (target.locked) {
                // H1：状态锁（已发布/已关闭）或答卷锁（BR-10 历史答案的选项引用不能破）都会拦住改题型
                throw new BizException(ErrorCode.BAD_REQUEST,
                        (target.statusLocked
                                ? "问卷已" + statusName(target.survey.getStatus()) + "，题目已锁定（需求书 §4.3）"
                                : "该问卷已有 " + target.survey.getSheetCount() + " 份答卷，题型已锁定")
                                + "，不能改为" + typeName(newType));
            }
            if (surveys.changeQuestionType(questionId, target.question.getType(), newType, title, isRequired,
                    normalizeMaxChoice(newType, form.getMaxChoice(), currentOptionCount)) == 0) {
                throw new BizException(ErrorCode.ILLEGAL_STATE_TRANSITION, "题目已被修改，请刷新后重试");
            }
            // 题型从选择题改成填空：残留选项按 §4.3 物理删除（能走到这里必然是草稿且无答卷，否则上面已拦）
            if (!Constants.isChoice(newType) && Constants.isChoice(target.question.getType())) {
                surveys.hardDeleteQuestionOptions(questionId);
            }
        } else {
            surveys.updateQuestionText(questionId, title, isRequired, maxChoice);
        }
        return listQuestions(scope, uid, target.survey.getId());
    }

    /* ---------------- DM-12 / §4.3：删题 ---------------- */

    /**
     * DM-12/FR-12/§4.3：删除题目。已发布/已关闭<b>或有</b>答卷 → 逻辑删除（历史答卷仍按 question_id 还原）；
     * 草稿且无答卷 → 物理删除。
     *
     * @return 是否走了逻辑删除（前端据此提示「已隐藏，历史答卷不受影响」）
     */
    @Transactional
    public boolean delete(AdminScope scope, long uid, long questionId) {
        Target target = requireQuestion(scope, uid, questionId);
        if (target.locked) {
            surveys.softDeleteQuestion(questionId);
            return true;
        }
        surveys.hardDeleteQuestion(questionId);
        // 物理删掉一题后剩下的题号会断档，按 DM-11 整批重排补上
        renumber(target.survey.getId(), surveys.listQuestionOrder(target.survey.getId()));
        return false;
    }

    /* ---------------- 选项增删改（§4.3 同题目一套规则） ---------------- */

    /**
     * 新增选项。<b>方案 §6.2 只列了选项的 PUT/DELETE</b>，但 FR-08 要求「选择题至少 2 个选项」，
     * 已有题目补选项没有别的入口（删题重建在有答卷时被 §4.3 禁止），故本接口是必要的补充，
     * 已在 PR 说明里作为方案缺口上报，不自行改动其他口径。
     *
     * <p>H1 后本接口只在草稿态可用（加选项属于改结构），并补 {@code @Transactional} 与同类写方法对齐（L1）。
     */
    @Transactional
    public List<QuestionVO> addOption(AdminScope scope, long uid, long questionId, OptionFormDTO form) {
        Target target = requireQuestion(scope, uid, questionId);
        requireStructureEditable(target.survey);
        if (!Constants.isChoice(target.question.getType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "填空题没有选项，不能添加选项");
        }
        List<QuestionOption> existing = surveys.listOptionOrder(questionId);
        if (existing.size() >= Constants.MAX_OPTIONS_PER_QUESTION) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "单题选项最多 " + Constants.MAX_OPTIONS_PER_QUESTION + " 个");
        }
        int sort = existing.isEmpty() ? 1 : existing.get(existing.size() - 1).getSortOrder() + 1;
        surveys.insertOption(questionId, requireOptionContent(form == null ? null : form.getContent()), sort);
        return listQuestions(scope, uid, target.survey.getId());
    }

    /** DM-12：改选项文案。§4.3 下「有答卷时选项可改的只有文案」，本接口正是该语义。 */
    public List<QuestionVO> updateOption(AdminScope scope, long uid, long optionId, OptionFormDTO form) {
        Target target = requireOption(scope, uid, optionId);
        surveys.updateOptionContent(optionId, requireOptionContent(form == null ? null : form.getContent()));
        return listQuestions(scope, uid, target.survey.getId());
    }

    /**
     * FR-12/§4.3：删选项。已发布/已关闭<b>或有</b>答卷 → 逻辑删除；草稿且无答卷 → 物理删除并重排剩余序号。
     *
     * <p>BR-04 的「选择题至少 2 个选项」在<b>非草稿</b>问卷上直接拦住删到只剩 1 个的情况：
     * 已发布的卷结构锁死、不能加选项回来，若允许删到 1 个，游客打开就是不合规的选择题（DM-09 被绕过）。
     * 草稿态不设此限（还能加回来），保持原有行为不变。
     */
    @Transactional
    public List<QuestionVO> deleteOption(AdminScope scope, long uid, long optionId) {
        Target target = requireOption(scope, uid, optionId);
        long questionId = target.question.getId();
        if (target.statusLocked && Constants.isChoice(target.question.getType())
                && surveys.listOptionOrder(questionId).size() <= Constants.MIN_OPTIONS_FOR_CHOICE) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "选择题至少保留 " + Constants.MIN_OPTIONS_FOR_CHOICE + " 个选项（BR-04），"
                            + "已发布的问卷不能删到低于该下限");
        }
        if (target.locked) {
            surveys.softDeleteOption(optionId);
        } else {
            surveys.hardDeleteOption(optionId);
            List<QuestionOption> rest = surveys.listOptionOrder(questionId);
            List<Long> ids = new ArrayList<>();
            for (QuestionOption option : rest) {
                ids.add(option.getId());
            }
            surveys.renumberOptions(questionId, ids);
        }
        return listQuestions(scope, uid, target.survey.getId());
    }

    /* ---------------- 内部 ---------------- */

    /** 题目 + 所属问卷 + 两把锁（状态锁 / 删除方式锁），避免每个方法重复查两遍。 */
    private static final class Target {
        private Question question;
        private AdminSurveyRow survey;
        /** 状态锁：问卷已离开草稿（需求书 §4.3「已发布：题目锁定」）。 */
        private boolean statusLocked;
        /** 删除方式锁：状态锁 ∪ 已有答卷；true 时删除走逻辑删除。 */
        private boolean locked;
    }

    private Target requireQuestion(AdminScope scope, long uid, long questionId) {
        Question question = surveys.findQuestionById(questionId);
        if (question == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "题目不存在或已删除");
        }
        return fill(question, surveyService.require(scope, uid, question.getSurveyId()));
    }

    private Target requireOption(AdminScope scope, long uid, long optionId) {
        QuestionOption option = surveys.findOptionById(optionId);
        if (option == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "选项不存在或已删除");
        }
        return requireQuestion(scope, uid, option.getQuestionId());
    }

    private Target fill(Question question, AdminSurveyRow survey) {
        Target target = new Target();
        target.question = question;
        target.survey = survey;
        // H1：状态锁看 status，删除方式锁 = 状态锁 ∪ 答卷数（复用列表 SQL 已带回的 sheet_count，不再单独查）
        target.statusLocked = survey.getStatus() != Constants.SURVEY_DRAFT;
        target.locked = target.statusLocked || survey.getSheetCount() > 0;
        return target;
    }

    /**
     * H1：非草稿问卷的题目结构不可变（需求书 §4.3 状态机「已发布：题目锁定」）。
     * 加题 / 加选项 / 移序属于改结构 → 40903；改题干与选项文案不受本方法约束。
     */
    private void requireStructureEditable(AdminSurveyRow survey) {
        if (survey.getStatus() != Constants.SURVEY_DRAFT) {
            throw new BizException(ErrorCode.ILLEGAL_STATE_TRANSITION,
                    "问卷已" + statusName(survey.getStatus()) + "，题目已锁定（需求书 §4.3），"
                            + "只能修改题干与选项文案");
        }
    }

    private static String statusName(int status) {
        if (status == Constants.SURVEY_PUBLISHED) {
            return "发布";
        }
        if (status == Constants.SURVEY_CLOSED) {
            return "关闭";
        }
        return "离开草稿";
    }

    private void validateForm(QuestionFormDTO form, String label) {
        if (form == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, label + "内容为空");
        }
        Integer type = form.getType();
        if (type == null || !isQuestionType(type)) {
            throw new BizException(ErrorCode.BAD_REQUEST, label + "题型只能是 1 单选 / 2 多选 / 3 填空");
        }
        requireQuestionTitle(form.getTitle());
        if (Constants.isChoice(type)) {
            int count = optionCount(form);
            if (count < Constants.MIN_OPTIONS_FOR_CHOICE) {
                throw new BizException(ErrorCode.BAD_REQUEST, label + "选择题至少需要 "
                        + Constants.MIN_OPTIONS_FOR_CHOICE + " 个选项");
            }
            if (count > Constants.MAX_OPTIONS_PER_QUESTION) {
                throw new BizException(ErrorCode.BAD_REQUEST, label + "单题选项最多 "
                        + Constants.MAX_OPTIONS_PER_QUESTION + " 个");
            }
        }
    }

    private static int optionCount(QuestionFormDTO form) {
        return form.getOptions() == null ? 0 : form.getOptions().size();
    }

    private String requireQuestionTitle(String raw) {
        String title = raw == null ? "" : raw.trim();
        if (title.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "题干不能为空");
        }
        if (title.codePointCount(0, title.length()) > Constants.QUESTION_TITLE_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "题干不能超过 " + Constants.QUESTION_TITLE_MAX + " 字（当前 "
                            + title.codePointCount(0, title.length()) + " 字）");
        }
        return title;
    }

    private String requireOptionContent(String raw) {
        String content = raw == null ? "" : raw.trim();
        if (content.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "选项文案不能为空");
        }
        if (content.codePointCount(0, content.length()) > Constants.OPTION_CONTENT_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "选项文案不能超过 " + Constants.OPTION_CONTENT_MAX + " 字");
        }
        return content;
    }

    /**
     * 多选上限归一（BR-08）：只有多选题允许 max_choice，单选/填空一律置 NULL；
     * 给了值则必须落在 2 ~ 现有选项数之间（演示数据即 type=2 且 max_choice=3、选项 5 个）。
     */
    private Integer normalizeMaxChoice(int type, Integer maxChoice, int optionCount) {
        if (type != Constants.Q_TYPE_MULTI) {
            return null;
        }
        if (maxChoice == null) {
            return null;
        }
        if (maxChoice < Constants.MIN_OPTIONS_FOR_CHOICE) {
            throw new BizException(ErrorCode.BAD_REQUEST, "多选题的可选上限至少为 2");
        }
        if (optionCount > 0 && maxChoice > optionCount) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "可选上限不能超过选项数量（当前 " + optionCount + " 个）");
        }
        return maxChoice;
    }

    private static boolean isQuestionType(int type) {
        return type == Constants.Q_TYPE_SINGLE || type == Constants.Q_TYPE_MULTI || type == Constants.Q_TYPE_TEXT;
    }

    private static String typeName(int type) {
        if (type == Constants.Q_TYPE_SINGLE) {
            return "单选";
        }
        if (type == Constants.Q_TYPE_MULTI) {
            return "多选";
        }
        return "填空";
    }

    private static int indexOf(List<Question> list, long questionId) {
        for (int index = 0; index < list.size(); index++) {
            if (list.get(index).getId() != null && list.get(index).getId() == questionId) {
                return index;
            }
        }
        throw new BizException(ErrorCode.NOT_FOUND, "题目不在该问卷的排序序列中");
    }

    private static QuestionVO toVO(Question question) {
        QuestionVO vo = new QuestionVO();
        vo.setId(question.getId());
        vo.setType(question.getType());
        vo.setTitle(question.getTitle());
        vo.setRequired(question.getIsRequired() == Constants.FLAG_YES);
        vo.setSortOrder(question.getSortOrder());
        vo.setMaxChoice(question.getMaxChoice());
        vo.setOptions(new ArrayList<>());
        return vo;
    }
}
