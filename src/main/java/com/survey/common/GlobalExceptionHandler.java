package com.survey.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;

/**
 * 统一异常出口（方案 §2.2、§6.3）：异常一律翻译成 {code,msg,data}，HTTP 状态按错误码表映射。
 * 参数校验在 service 层手工做（§1.5 不引额外依赖），失败抛 BizException(40001)。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResult<Void>> handleBiz(BizException ex) {
        ErrorCode code = ex.getErrorCode();
        return ResponseEntity.status(code.httpStatus()).body(ApiResult.fail(code, ex.getMessage()));
    }

    /** DM-04：答卷校验失败带 questionId，前端按它滚动定位（失败不丢已填内容）。 */
    @ExceptionHandler(AnswerValidateException.class)
    public ResponseEntity<ApiResult<Long>> handleAnswerValidate(AnswerValidateException ex) {
        ErrorCode code = ex.getErrorCode();
        return ResponseEntity.status(code.httpStatus())
                .body(new ApiResult<>(code.code(), ex.getMessage(), ex.getQuestionId()));
    }

    /** 唯一索引兜底：注册重名撞 uk_username（BR-01）时到这里。 */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiResult<Void>> handleDuplicate(DuplicateKeyException ex) {
        log.warn("duplicate key: {}", ex.getMessage());
        return ResponseEntity.status(ErrorCode.BAD_REQUEST.httpStatus())
                .body(ApiResult.fail(ErrorCode.BAD_REQUEST, "记录已存在（唯一约束冲突）"));
    }

    /** 请求体非法 JSON / 字段类型不匹配。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResult<Void>> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(ErrorCode.BAD_REQUEST.httpStatus())
                .body(ApiResult.fail(ErrorCode.BAD_REQUEST, "请求体格式错误"));
    }

    /** 查询参数类型不匹配（如 ?page=abc）：按参数校验失败处理，不落到 500。 */
    @ExceptionHandler(TypeMismatchException.class)
    public ResponseEntity<ApiResult<Void>> handleTypeMismatch(TypeMismatchException ex) {
        return ResponseEntity.status(ErrorCode.BAD_REQUEST.httpStatus())
                .body(ApiResult.fail(ErrorCode.BAD_REQUEST, "查询参数格式错误"));
    }

    /** 会话失效等容器层异常，按未登录处理。 */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResult<Void>> handleIllegalState(IllegalStateException ex) {
        log.warn("illegal state: {}", ex.getMessage());
        return ResponseEntity.status(ErrorCode.SERVER_ERROR.httpStatus())
                .body(ApiResult.fail(ErrorCode.SERVER_ERROR, ErrorCode.SERVER_ERROR.msg()));
    }

    @ExceptionHandler(IOException.class)
    public ResponseEntity<ApiResult<Void>> handleIo(IOException ex) {
        log.warn("io error: {}", ex.getMessage());
        return ResponseEntity.status(ErrorCode.SERVER_ERROR.httpStatus())
                .body(ApiResult.fail(ErrorCode.SERVER_ERROR, ErrorCode.SERVER_ERROR.msg()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResult<Void>> handleOther(Exception ex) {
        log.error("unhandled exception", ex);
        return ResponseEntity.status(ErrorCode.SERVER_ERROR.httpStatus())
                .body(ApiResult.fail(ErrorCode.SERVER_ERROR, ErrorCode.SERVER_ERROR.msg()));
    }
}
