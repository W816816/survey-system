package com.survey.web;

import com.survey.common.ApiResult;
import com.survey.common.RequireLogin;
import com.survey.common.Sessions;
import com.survey.model.dto.SubmitAnswerDTO;
import com.survey.model.vo.MySheetVO;
import com.survey.model.vo.SheetDetailVO;
import com.survey.model.vo.SubmitAnswerVO;
import com.survey.service.AnswerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.List;

/**
 * 答卷提交 / 我的答卷 / 单份回看（方案 §6.1、§9 第 4 步；验收 DM-04~DM-07、M3）。
 *
 * <p>鉴权列写「登录」：类上加 {@code @RequireLogin}，LoginInterceptor 未登录直接 401（§1.3）。
 */
@RestController
@RequireLogin
public class AnswerController {

    private final AnswerService answerService;

    public AnswerController(AnswerService answerService) {
        this.answerService = answerService;
    }

    /** DM-04~06：提交答卷（一人一卷，重复提交 40901）。 */
    @PostMapping("/api/surveys/{id}/answers")
    public ApiResult<SubmitAnswerVO> submit(@PathVariable("id") long id,
                                            @RequestBody SubmitAnswerDTO dto,
                                            HttpServletRequest request) {
        long uid = Sessions.uid(request);
        return ApiResult.ok(answerService.submit(id, uid, dto));
    }

    /** DM-07/FR-06：我的答卷（只读，submit_time 倒序）。 */
    @GetMapping("/api/answers/mine")
    public ApiResult<List<MySheetVO>> mine(HttpServletRequest request) {
        long uid = Sessions.uid(request);
        return ApiResult.ok(answerService.listMine(uid));
    }

    /** M3：单份答卷回看（本人 only，非本人 404）。 */
    @GetMapping("/api/answers/{sheetId}")
    public ApiResult<SheetDetailVO> detail(@PathVariable("sheetId") long sheetId,
                                           HttpServletRequest request) {
        long uid = Sessions.uid(request);
        return ApiResult.ok(answerService.sheetDetail(sheetId, uid));
    }
}
