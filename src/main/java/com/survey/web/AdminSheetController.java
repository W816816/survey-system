package com.survey.web;

import com.survey.common.AdminScope;
import com.survey.common.RequireLogin;
import com.survey.service.AdminSheetService;
import com.survey.service.ExportService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员入口 {@code /api/admin/sheets/**} 与 {@code /api/admin/surveys/{id}/export}（§6.2，DM-13/14）。
 *
 * <p>进入前提由 {@code AdminInterceptor} 保证：未登录 401、非 ADMIN 403（BR-13）。
 */
@RestController
@RequestMapping("/api/admin")
@RequireLogin
public class AdminSheetController extends SheetAdminController {

    public AdminSheetController(AdminSheetService sheetService, ExportService exportService) {
        super(sheetService, exportService);
    }

    @Override
    protected AdminScope scope() {
        return AdminScope.ADMIN;
    }
}
