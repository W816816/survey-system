package com.survey.common;

/**
 * DM-04 答卷校验失败：定位到具体题目，前端按 {@code questionId} 滚动定位。
 *
 * <p>错误码沿用方案 §6.3 已定稿的 40001（参数校验失败，HTTP 400）——DM-04 里的
 * {@code ANSWER_VALIDATE} 是语义名，不是新增错误码数值；数值口径变更需报批，不在本步范围内。
 * {@code questionId} 由 {@code GlobalExceptionHandler} 放进响应体的 {@code data} 字段。
 */
public class AnswerValidateException extends BizException {

    private final long questionId;

    public AnswerValidateException(long questionId, String message) {
        super(ErrorCode.BAD_REQUEST, message);
        this.questionId = questionId;
    }

    public long getQuestionId() {
        return questionId;
    }
}
