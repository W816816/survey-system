package com.survey.service;

import com.survey.common.AdminScope;
import com.survey.common.BizException;
import com.survey.common.Constants;
import com.survey.common.ErrorCode;
import com.survey.mapper.AdminSurveyMapper;
import com.survey.model.do_.AdminSurveyRow;
import com.survey.model.do_.QuestionCheckRow;
import com.survey.model.dto.SurveyFormDTO;
import com.survey.model.vo.AdminSurveyVO;
import com.survey.model.vo.PageVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端问卷读写（方案 §6.2、§9 第 3 步；验收 DM-08 / DM-09 / DM-10 / DM-17）。
 *
 * <p>两套入口共用本类，靠 {@link AdminScope} 区分可见范围（§4.1）：
 * <ul>
 *   <li>{@code ADMIN}（{@code /api/admin/**}）：管理员，可见并管理<b>全部</b>问卷；</li>
 *   <li>{@code MINE}（{@code /api/my-admin/**}）：can_publish 用户，任何读写都强制
 *       {@code creator_id = 当前用户}。越权访问别人的问卷返回 <b>40401 而不是 403</b>——
 *       与前台 BR-03 同一思路，不向越权者确认「该问卷存在」。</li>
 * </ul>
 *
 * <p>状态机（DM-10）只允许 0→1→2 与 2→1，白名单在 {@link Constants#SURVEY_TRANSITIONS}；
 * 更新走带 {@code status = from} 的 CAS，并发下抢不到转移的请求拿 40903 而不是覆盖对方结果。
 * 删除永远是逻辑删除（FR-09），与题目/选项的 §4.3 三档规则相互独立。
 */
@Service
public class AdminSurveyService {

    private final AdminSurveyMapper surveys;

    public AdminSurveyService(AdminSurveyMapper surveys) {
        this.surveys = surveys;
    }

    /* ---------------- 查询 ---------------- */

    /** FR-07：管理端问卷分页列表，可按状态与标题关键字筛选。 */
    public PageVO<AdminSurveyVO> list(AdminScope scope, long uid, Integer status, String keyword, int page, int size) {
        int safePage = page < 1 ? Constants.DEFAULT_PAGE : page;
        int safeSize = size < 1 || size > Constants.MAX_SIZE ? Constants.DEFAULT_SIZE : size;
        Map<String, Object> filters = buildFilters(scope, uid, status, keyword);
        long total = surveys.count(filters);
        List<AdminSurveyVO> list = new ArrayList<>();
        if (total > 0) {
            for (AdminSurveyRow row : surveys.list(filters, safeSize, (safePage - 1) * (long) safeSize)) {
                // 列表不逐行跑发布校验（N 次查询换 1 次按钮置灰不值当），publishable 只在 detail 给出
                list.add(toVO(row, false));
            }
        }
        return new PageVO<>(list, total, safePage, safeSize);
    }

    /** FR-07：问卷详情（编辑页头部），带 §4.3 判定结果与发布可行性。 */
    public AdminSurveyVO detail(AdminScope scope, long uid, long surveyId) {
        return toVO(require(scope, uid, surveyId), true);
    }

    /* ---------------- DM-08：新建 / 编辑 ---------------- */

    /**
     * DM-08/FR-07：新建问卷，服务端校验标题后以草稿态落库。
     *
     * @return 新问卷 id
     */
    public long create(AdminScope scope, long uid, SurveyFormDTO form) {
        String title = requireTitle(form == null ? null : form.getTitle());
        String description = normalizeDescription(form.getDescription());
        // 新建恒为草稿（DM-08「保存后状态为草稿」）；/my-admin 的 creator_id 强制为当前用户（§4.1）
        // ADMIN 与 MINE 都把创建人记为当前操作者：管理员建的卷归管理员，can_publish 建的归自己（§4.1）
        return surveys.insert(title, description, Constants.SURVEY_DRAFT, uid);
    }

    /**
     * DM-08/FR-07：编辑标题与描述。<b>不改状态</b>——状态只能走 publish/close/reopen（DM-10）。
     *
     * @throws BizException 40401 问卷不存在或不属于当前用户
     */
    public void update(AdminScope scope, long uid, long surveyId, SurveyFormDTO form) {
        require(scope, uid, surveyId);
        String title = requireTitle(form == null ? null : form.getTitle());
        String description = normalizeDescription(form.getDescription());
        surveys.updateText(surveyId, title, description);
    }

    /* ---------------- DM-10：状态机 ---------------- */

    /** DM-09/DM-10：发布（0→1）。发布校验不通过 → 40902 且状态保持草稿（FR-08）。 */
    public AdminSurveyVO publish(AdminScope scope, long uid, long surveyId) {
        AdminSurveyRow survey = require(scope, uid, surveyId);
        List<String> problems = publishProblems(surveyId);
        if (!problems.isEmpty()) {
            // 先校验再转移：不通过时状态不动，满足 DM-09「不通过保持草稿」
            throw new BizException(ErrorCode.PUBLISH_CHECK_FAILED, String.join("；", problems));
        }
        return transition(survey, Constants.SURVEY_DRAFT, Constants.SURVEY_PUBLISHED);
    }

    /** DM-10：关闭（1→2）。已关闭问卷不可作答但历史可回看（BR-11）。 */
    public AdminSurveyVO close(AdminScope scope, long uid, long surveyId) {
        return transition(require(scope, uid, surveyId), Constants.SURVEY_PUBLISHED, Constants.SURVEY_CLOSED);
    }

    /** DM-10：重新开放（2→1）。 */
    public AdminSurveyVO reopen(AdminScope scope, long uid, long surveyId) {
        return transition(require(scope, uid, surveyId), Constants.SURVEY_CLOSED, Constants.SURVEY_PUBLISHED);
    }

    /**
     * DM-10：删除问卷。<b>永远是逻辑删除</b>（FR-09/§4.3 末行），与题目/选项的删除规则独立；
     * 已有答卷时由前端二次确认（FR-09），后端不因此拒绝。
     */
    public void delete(AdminScope scope, long uid, long surveyId) {
        require(scope, uid, surveyId);
        surveys.softDelete(surveyId);
    }

    /* ---------------- DM-09：发布校验 ---------------- */

    /**
     * DM-09/BR-04：发布前校验，返回全部不通过项（一次查完，前端能一次看到所有问题而不是逐个试）。
     *
     * @return 空列表表示可发布
     */
    public List<String> publishProblems(long surveyId) {
        List<QuestionCheckRow> questions = surveys.listForPublishCheck(surveyId);
        List<String> problems = new ArrayList<>();
        if (questions.size() < Constants.MIN_QUESTIONS_TO_PUBLISH) {
            problems.add("问卷至少需要 " + Constants.MIN_QUESTIONS_TO_PUBLISH + " 道题目");
            return problems;
        }
        for (QuestionCheckRow question : questions) {
            String label = "第 " + question.getSortOrder() + " 题";
            if (isBlank(question.getTitle())) {
                problems.add(label + "题干不能为空");
            }
            if (Constants.isChoice(question.getType()) && question.getOptionCount() < Constants.MIN_OPTIONS_FOR_CHOICE) {
                problems.add(label + "选择题至少需要 " + Constants.MIN_OPTIONS_FOR_CHOICE + " 个选项");
            }
        }
        return problems;
    }

    /* ---------------- 归属与范围 ---------------- */

    /**
     * 取问卷并按范围校验归属（DM-17 的 /my-admin 部分）。所有写操作先过这里。
     *
     * @throws BizException 40401 不存在、已删除，或（MINE 范围下）不属于当前用户
     */
    public AdminSurveyRow require(AdminScope scope, long uid, long surveyId) {
        Long creator = scope.creatorFilter(uid);
        AdminSurveyRow survey = creator == null
                ? surveys.findById(surveyId)
                : surveys.findByIdAndCreator(surveyId, creator);
        if (survey == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "问卷不存在或无权访问");
        }
        return survey;
    }

    /* ---------------- 内部 ---------------- */

    /**
     * DM-10：状态转移。先校验<b>本动作要求的起始状态</b>，再查 §5 白名单，最后走 CAS。
     *
     * <p>起始状态必须显式声明：白名单里同时存在 {@code 0→1}（publish）与 {@code 2→1}（reopen），
     * 只按目标状态查白名单会让草稿卷调 reopen 也命中 {@code 0→1} 直接上线，绕过 DM-09 的发布校验。
     * 三个动作各自钉死起点，转移路径才是唯一的。
     *
     * @param expectFrom 本动作要求的当前状态，不符 → 40903
     * @param to         目标状态
     */
    private AdminSurveyVO transition(AdminSurveyRow survey, int expectFrom, int to) {
        int from = survey.getStatus();
        if (from != expectFrom) {
            throw new BizException(ErrorCode.ILLEGAL_STATE_TRANSITION,
                    "当前状态为「" + statusName(from) + "」，不允许该操作");
        }
        if (!Constants.isAllowedTransition(from, to)) {
            throw new BizException(ErrorCode.ILLEGAL_STATE_TRANSITION,
                    "不允许从「" + statusName(from) + "」变更为「" + statusName(to) + "」");
        }
        if (surveys.changeStatus(survey.getId(), from, to) == 0) {
            // 状态在读取与更新之间被别的请求改掉了（CAS 失败）
            throw new BizException(ErrorCode.ILLEGAL_STATE_TRANSITION, "问卷状态已变更，请刷新后重试");
        }
        return toVO(surveys.findById(survey.getId()), false);
    }

    private Map<String, Object> buildFilters(AdminScope scope, long uid, Integer status, String keyword) {
        Map<String, Object> filters = new LinkedHashMap<>();
        // 范围条件走 mapper 的白名单列 creatorId（值仍是绑定参数），不是拼 SQL
        Long creator = scope.creatorFilter(uid);
        if (creator != null) {
            filters.put("creatorId", creator);
        }
        if (status != null) {
            if (status < Constants.SURVEY_DRAFT || status > Constants.SURVEY_CLOSED) {
                throw new BizException(ErrorCode.BAD_REQUEST, "状态取值只能是 0 草稿 / 1 已发布 / 2 已关闭");
            }
            filters.put("status", status);
        }
        String trimmed = keyword == null ? "" : keyword.trim();
        if (!trimmed.isEmpty()) {
            filters.put("keyword", "%" + likeEscape(trimmed) + "%");
        }
        return filters;
    }

    /** 关键字里的 LIKE 通配符按字面匹配，否则用户输入 % 会退化成全表匹配。 */
    private static String likeEscape(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private AdminSurveyVO toVO(AdminSurveyRow row, boolean withPublishable) {
        AdminSurveyVO vo = new AdminSurveyVO();
        vo.setId(row.getId());
        vo.setTitle(row.getTitle());
        vo.setDescription(row.getDescription());
        vo.setStatus(row.getStatus());
        vo.setStatusName(statusName(row.getStatus()));
        vo.setCreatorId(row.getCreatorId());
        vo.setCreatorName(row.getCreatorName());
        vo.setQuestionCount(row.getQuestionCount());
        vo.setSheetCount(row.getSheetCount());
        // H1：锁定与否先看状态（需求书 §4.3「已发布：题目锁定」），再看有无答卷（FR-12/BR-10）
        vo.setTypeLocked(row.getStatus() != Constants.SURVEY_DRAFT || row.getSheetCount() > 0);
        vo.setCreateTime(row.getCreateTime());
        vo.setUpdateTime(row.getUpdateTime());
        if (withPublishable) {
            vo.setPublishable(row.getStatus() == Constants.SURVEY_DRAFT && publishProblems(row.getId()).isEmpty());
        }
        return vo;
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

    private String requireTitle(String raw) {
        String title = raw == null ? "" : raw.trim();
        if (title.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "标题不能为空");
        }
        if (title.codePointCount(0, title.length()) > Constants.SURVEY_TITLE_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST, "标题不能超过 " + Constants.SURVEY_TITLE_MAX + " 字");
        }
        return title;
    }

    private String normalizeDescription(String raw) {
        if (raw == null) {
            return null;
        }
        String description = raw.trim();
        if (description.codePointCount(0, description.length()) > Constants.SURVEY_DESC_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST, "描述不能超过 " + Constants.SURVEY_DESC_MAX + " 字");
        }
        return description.isEmpty() ? null : description;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
