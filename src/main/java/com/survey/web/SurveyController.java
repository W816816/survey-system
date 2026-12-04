package com.survey.web;

import com.survey.common.ApiResult;
import com.survey.common.Constants;
import com.survey.common.Sessions;
import com.survey.model.vo.AnswerPageVO;
import com.survey.model.vo.PageVO;
import com.survey.model.vo.SurveyVO;
import com.survey.service.SurveyService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

/**
 * 前台问卷浏览接口（方案 §6.1：{@code GET /api/surveys}、{@code GET /api/surveys/{id}}；验收 DM-02 / DM-03）。
 *
 * <p>鉴权列写「可选登录」：这两个接口<b>不加</b> {@code @RequireLogin}（需求书 §2.1 游客可浏览已发布问卷、
 * 方案 §8.2a）。未登录时以 {@link Constants#GUEST_UID} 作哨兵 uid，submitted 恒 false；
 * 游客点「提交」由前端跳登录（BR-05），真正的作答接口在第 4 步出 401。
 */
@RestController
@RequestMapping("/api")
public class SurveyController {

    private final SurveyService surveyService;

    public SurveyController(SurveyService surveyService) {
        this.surveyService = surveyService;
    }

    /** FR-02：已发布问卷分页列表；登录用户额外带出「已完成」标记。 */
    @GetMapping("/surveys")
    public ApiResult<PageVO<SurveyVO>> list(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            HttpServletRequest request) {
        return ApiResult.ok(surveyService.listPublic(page, size, uid(request)));
    }

    /** FR-03：问卷详情（题目 + 选项，按 sort_order 升序）；不存在/未发布 → 40401。 */
    @GetMapping("/surveys/{id}")
    public ApiResult<AnswerPageVO> detail(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(surveyService.detail(id, uid(request)));
    }

    private long uid(HttpServletRequest request) {
        Long uid = Sessions.uid(request);
        return uid == null ? Constants.GUEST_UID : uid;
    }
}
