package com.survey.web;

import com.survey.common.AdminScope;
import com.survey.common.ApiResult;
import com.survey.common.BizException;
import com.survey.common.ErrorCode;
import com.survey.common.Sessions;
import com.survey.model.dto.OptionFormDTO;
import com.survey.model.dto.QuestionFormDTO;
import com.survey.model.dto.QuestionUpdateDTO;
import com.survey.model.dto.SurveyFormDTO;
import com.survey.model.vo.AdminSurveyVO;
import com.survey.model.vo.PageVO;
import com.survey.model.vo.QuestionVO;
import com.survey.model.vo.StatVO;
import com.survey.service.AdminSurveyService;
import com.survey.service.QuestionAdminService;
import com.survey.service.StatService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端接口的公共实现（方案 §6.2、§9 第 3 步；验收 DM-08~DM-12、DM-17）。
 *
 * <p>{@code /api/admin/**} 与 {@code /api/my-admin/**} 是<b>同一套接口的两个前缀</b>，
 * 差别只在数据范围（§4.1）：前者 ADMIN 且不限创建人，后者 can_publish 且强制 {@code creator_id=自己}。
 * 因此这里写一份 handler，由两个子类给出 {@link #scope()} 与类级路径前缀，避免逻辑抄两遍导致口径漂移。
 *
 * <p>鉴权分工：
 * <ul>
 *   <li>未登录 → {@code LoginInterceptor}（{@code @RequireLogin} 在子类上）出 401；</li>
 *   <li>{@code /api/admin/**} 的非 ADMIN → {@code AdminInterceptor} 出 403（BR-13，拦截器已挡，本类不再判）；</li>
 *   <li>{@code /api/my-admin/**} 不在 AdminInterceptor 范围内（否则 can_publish 用户进不来），
 *       由 {@link #uid(HttpServletRequest)} 现场校验「ADMIN 或 can_publish」，否则 40301。</li>
 * </ul>
 */
public abstract class SurveyAdminController {

    protected final AdminSurveyService surveyService;
    protected final QuestionAdminService questionService;
    protected final StatService statService;

    protected SurveyAdminController(AdminSurveyService surveyService,
                                    QuestionAdminService questionService,
                                    StatService statService) {
        this.surveyService = surveyService;
        this.questionService = questionService;
        this.statService = statService;
    }

    /** 本 Controller 的数据范围（§4.1）。 */
    protected abstract AdminScope scope();

    /* ---------------- 问卷 ---------------- */

    /** FR-07/DM-08：问卷列表（全部状态，含草稿）。 */
    @GetMapping("/surveys")
    public ApiResult<PageVO<AdminSurveyVO>> list(
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            HttpServletRequest request) {
        return ApiResult.ok(surveyService.list(scope(), uid(request), status, keyword, page, size));
    }

    /** FR-07/DM-08：新建问卷，返回新 id；服务端强制落草稿态。 */
    @PostMapping("/surveys")
    public ApiResult<Map<String, Object>> create(@RequestBody SurveyFormDTO form, HttpServletRequest request) {
        long id = surveyService.create(scope(), uid(request), form);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", id);
        return ApiResult.ok(data);
    }

    /** FR-07：问卷详情（编辑页头部）。 */
    @GetMapping("/surveys/{id}")
    public ApiResult<AdminSurveyVO> detail(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(surveyService.detail(scope(), uid(request), id));
    }

    /** DM-08：编辑标题与描述（状态不在此改）。 */
    @PutMapping("/surveys/{id}")
    public ApiResult<AdminSurveyVO> update(@PathVariable("id") long id,
                                           @RequestBody SurveyFormDTO form,
                                           HttpServletRequest request) {
        surveyService.update(scope(), uid(request), id, form);
        return ApiResult.ok(surveyService.detail(scope(), uid(request), id));
    }

    /** FR-09/DM-10：删除问卷（逻辑删除）。 */
    @DeleteMapping("/surveys/{id}")
    public ApiResult<Void> delete(@PathVariable("id") long id, HttpServletRequest request) {
        surveyService.delete(scope(), uid(request), id);
        return ApiResult.ok();
    }

    /** DM-09/DM-10：发布（0→1）；校验不通过 40902 且保持草稿。 */
    @PostMapping("/surveys/{id}/publish")
    public ApiResult<AdminSurveyVO> publish(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(surveyService.publish(scope(), uid(request), id));
    }

    /** DM-10：关闭（1→2）。 */
    @PostMapping("/surveys/{id}/close")
    public ApiResult<AdminSurveyVO> close(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(surveyService.close(scope(), uid(request), id));
    }

    /** DM-10：重新开放（2→1）。 */
    @PostMapping("/surveys/{id}/reopen")
    public ApiResult<AdminSurveyVO> reopen(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(surveyService.reopen(scope(), uid(request), id));
    }

    /** DM-15 / FR-16：问卷统计（按题汇总选项人数与占比、填空原文，多选分母=答卷数）。 */
    @GetMapping("/surveys/{id}/stat")
    public ApiResult<StatVO> stat(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(statService.surveyStat(scope(), uid(request), id));
    }

    /* ---------------- 题目 ---------------- */

    /** FR-07/DM-12：题目列表（含选项与序号）。 */
    @GetMapping("/surveys/{id}/questions")
    public ApiResult<List<QuestionVO>> questions(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(questionService.listQuestions(scope(), uid(request), id));
    }

    /** FR-10/DM-11：批量加题（单事务），返回新建题目 id 列表。 */
    @PostMapping("/surveys/{id}/questions/batch")
    public ApiResult<Map<String, Object>> batchAdd(@PathVariable("id") long id,
                                                   @RequestBody List<QuestionFormDTO> forms,
                                                   HttpServletRequest request) {
        List<Long> created = questionService.batchAdd(scope(), uid(request), id, forms);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ids", created);
        data.put("count", created.size());
        return ApiResult.ok(data);
    }

    /** DM-12/FR-12：改题（有答卷时题型锁定）。返回改后的题目列表。 */
    @PutMapping("/questions/{id}")
    public ApiResult<List<QuestionVO>> updateQuestion(@PathVariable("id") long id,
                                                      @RequestBody QuestionUpdateDTO form,
                                                      HttpServletRequest request) {
        return ApiResult.ok(questionService.update(scope(), uid(request), id, form));
    }

    /** DM-12/§4.3：删题。返回 {@code softDeleted} 告知前端走的是逻辑删除还是物理删除。 */
    @DeleteMapping("/questions/{id}")
    public ApiResult<Map<String, Object>> deleteQuestion(@PathVariable("id") long id, HttpServletRequest request) {
        boolean softDeleted = questionService.delete(scope(), uid(request), id);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("softDeleted", softDeleted);
        return ApiResult.ok(data);
    }

    /** FR-11/DM-11：上移/下移（交换后整批重排）。 */
    @PostMapping("/questions/{id}/move")
    public ApiResult<List<QuestionVO>> move(@PathVariable("id") long id,
                                           @RequestParam("dir") String dir,
                                           HttpServletRequest request) {
        return ApiResult.ok(questionService.move(scope(), uid(request), id, dir));
    }

    /* ---------------- 选项 ---------------- */

    /** FR-08：补选项（方案 §6.2 未列本接口，理由见 {@code QuestionAdminService.addOption}）。 */
    @PostMapping("/questions/{id}/options")
    public ApiResult<List<QuestionVO>> addOption(@PathVariable("id") long id,
                                                 @RequestBody OptionFormDTO form,
                                                 HttpServletRequest request) {
        return ApiResult.ok(questionService.addOption(scope(), uid(request), id, form));
    }

    /** DM-12：改选项文案。 */
    @PutMapping("/options/{id}")
    public ApiResult<List<QuestionVO>> updateOption(@PathVariable("id") long id,
                                                    @RequestBody OptionFormDTO form,
                                                    HttpServletRequest request) {
        return ApiResult.ok(questionService.updateOption(scope(), uid(request), id, form));
    }

    /** FR-12/§4.3：删选项（有答卷 → 逻辑删除）。 */
    @DeleteMapping("/options/{id}")
    public ApiResult<List<QuestionVO>> deleteOption(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(questionService.deleteOption(scope(), uid(request), id));
    }

    /* ---------------- 内部 ---------------- */

    /**
     * 取当前用户并按入口校验发布权。
     *
     * <p>ADMIN 走 {@code AdminInterceptor} 已保证是管理员；MINE 需要「ADMIN 或 can_publish」
     * （§4.1「创建人 + can_publish 双重校验」），否则 40301。未登录由 {@code LoginInterceptor} 先出 401。
     */
    protected long uid(HttpServletRequest request) {
        long uid = Sessions.requireUid(request);
        if (scope() == AdminScope.MINE && !Sessions.isAdmin(request) && !Sessions.canPublish(request)) {
            throw new BizException(ErrorCode.FORBIDDEN, "该账号未获得发布权限");
        }
        return uid;
    }
}
