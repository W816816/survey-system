package com.survey.web;

import com.survey.common.AdminScope;
import com.survey.common.RequireLogin;
import com.survey.service.AdminSheetService;
import com.survey.service.ExportService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * can_publish 用户入口 {@code /api/my-admin/**}（§4.1、§6.2 末行）：只能看/导出自己问卷的答卷。
 *
 * <p>不挂 {@code AdminInterceptor}（否则 can_publish 的 USER 被 BR-13 挡住），
 * 发布权在 {@link SheetAdminController#uid} 里判。
 */
@RestController
@RequestMapping("/api/my-admin")
@RequireLogin
public class MyAdminSheetController extends SheetAdminController {

    public MyAdminSheetController(AdminSheetService sheetService, ExportService exportService) {
        super(sheetService, exportService);
    }

    @Override
    protected AdminScope scope() {
        return AdminScope.MINE;
    }
}
