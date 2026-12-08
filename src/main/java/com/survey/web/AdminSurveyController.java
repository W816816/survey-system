package com.survey.web;

import com.survey.common.AdminScope;
import com.survey.common.RequireLogin;
import com.survey.service.AdminSurveyService;
import com.survey.service.QuestionAdminService;
import com.survey.service.StatService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员入口 {@code /api/admin/surveys/**}（方案 §6.2、§4.1；验收 DM-17 的 /admin 部分）。
 *
 * <p>进入本类的前提由拦截器保证：未登录 401、已登录但 {@code role != ADMIN} 403（BR-13「一律」，
 * 不看问卷是否存在）。因此这里可管理<b>全部</b>问卷，不按 creator 过滤。
 */
@RestController
@RequestMapping("/api/admin")
@RequireLogin
public class AdminSurveyController extends SurveyAdminController {

    public AdminSurveyController(AdminSurveyService surveyService,
                                 QuestionAdminService questionService,
                                 StatService statService) {
        super(surveyService, questionService, statService);
    }

    @Override
    protected AdminScope scope() {
        return AdminScope.ADMIN;
    }
}
