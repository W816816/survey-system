package com.survey.web;

import com.survey.common.AdminScope;
import com.survey.common.ApiResult;
import com.survey.common.BizException;
import com.survey.common.ErrorCode;
import com.survey.common.Sessions;
import com.survey.model.vo.AdminSheetDetailVO;
import com.survey.model.vo.AdminSheetVO;
import com.survey.model.vo.PageVO;
import com.survey.service.AdminSheetService;
import com.survey.service.ExportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;

/**
 * 管理端答卷查看与 CSV 导出（方案 §6.2 / §9 第 5 步；验收 DM-13、DM-14、DM-20 CSV 部分）。
 *
 * <p>与 {@link SurveyAdminController} 同一套双前缀思路：{@code /api/admin/**} 看全部、
 * {@code /api/my-admin/**} 只看自己创建的问卷（§4.1、DM-17）。鉴权前置条件同
 * {@link SurveyAdminController#uid(HttpServletRequest)}。
 */
public abstract class SheetAdminController {

    protected final AdminSheetService sheetService;
    protected final ExportService exportService;

    protected SheetAdminController(AdminSheetService sheetService, ExportService exportService) {
        this.sheetService = sheetService;
        this.exportService = exportService;
    }

    protected abstract AdminScope scope();

    /** DM-13：答卷列表（筛选分页，带提交人与耗时）。 */
    @GetMapping("/sheets")
    public ApiResult<PageVO<AdminSheetVO>> list(
            @RequestParam(value = "surveyId", required = false) Long surveyId,
            @RequestParam(value = "from", required = false) String from,
            @RequestParam(value = "to", required = false) String to,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            HttpServletRequest request) {
        return ApiResult.ok(sheetService.list(scope(), uid(request), surveyId, from, to, page, size));
    }

    /** DM-13：答卷详情（按 question.sort_order + option.sort_order 还原文案）。 */
    @GetMapping("/sheets/{id}")
    public ApiResult<AdminSheetDetailVO> detail(@PathVariable("id") long id, HttpServletRequest request) {
        return ApiResult.ok(sheetService.detail(scope(), uid(request), id));
    }

    /** DM-14：CSV 下载；文件名用 RFC 5987 的 {@code filename*=UTF-8''...}（中文名不丢）。 */
    @GetMapping("/surveys/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable("id") long id, HttpServletRequest request) {
        ExportService.Export export = exportService.exportCsv(scope(), uid(request), id);
        String disposition = "attachment; filename=\"survey.csv\"; filename*="
                + ExportService.encodeFileName(export.getFileName());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .header(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8")
                .body(export.getContent().getBytes(StandardCharsets.UTF_8));
    }

    /** 取当前用户并按入口校验权限（与 {@link SurveyAdminController} 同口径）。 */
    protected long uid(HttpServletRequest request) {
        long uid = Sessions.requireUid(request);
        if (scope() == AdminScope.MINE && !Sessions.isAdmin(request) && !Sessions.canPublish(request)) {
            throw new BizException(ErrorCode.FORBIDDEN, "该账号未获得发布权限");
        }
        return uid;
    }
}
