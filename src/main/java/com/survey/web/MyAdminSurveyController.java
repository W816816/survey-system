package com.survey.web;

import com.survey.common.AdminScope;
import com.survey.common.RequireLogin;
import com.survey.service.AdminSurveyService;
import com.survey.service.QuestionAdminService;
import com.survey.service.StatService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * can_publish 用户入口 {@code /api/my-admin/**}（方案 §4.1、§6.2 末行；验收 DM-17 的 /my-admin 部分）。
 *
 * <p>与 {@link AdminSurveyController} 同一套 handler，只是范围收紧为「只看/只改自己创建的问卷」
 * （{@link AdminScope#MINE}）。本前缀<b>不</b>挂 {@code AdminInterceptor}——否则 can_publish 的 USER
 * 会被 BR-13 的「/admin/** 一律 403」挡住，也就没有独立入口的意义了；发布权在
 * {@code SurveyAdminController#uid} 里判（ADMIN 或 can_publish，否则 40301）。
 */
@RestController
@RequestMapping("/api/my-admin")
@RequireLogin
public class MyAdminSurveyController extends SurveyAdminController {

    public MyAdminSurveyController(AdminSurveyService surveyService,
                                   QuestionAdminService questionService,
                                   StatService statService) {
        super(surveyService, questionService, statService);
    }

    @Override
    protected AdminScope scope() {
        return AdminScope.MINE;
    }
}
