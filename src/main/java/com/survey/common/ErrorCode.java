package com.survey.common;

/**
 * 统一错误码（方案 §6.3）。code 与 HTTP 状态一一对应，前端 http.js 按 code 分派。
 */
public enum ErrorCode {

    OK(0, 200, "ok"),
    BAD_REQUEST(40001, 400, "参数校验失败"),
    UNAUTHORIZED(40101, 401, "未登录"),
    FORBIDDEN(40301, 403, "无权限"),
    NOT_FOUND(40401, 404, "资源不存在"),
    ALREADY_SUBMITTED(40901, 409, "已提交过本问卷"),
    PUBLISH_CHECK_FAILED(40902, 409, "发布校验不通过"),
    ILLEGAL_STATE_TRANSITION(40903, 409, "状态机非法转移"),
    ACCOUNT_LOCKED(42301, 423, "账号已锁定"),
    SERVER_ERROR(50000, 500, "服务器错误");

    private final int code;
    private final int httpStatus;
    private final String msg;

    ErrorCode(int code, int httpStatus, String msg) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.msg = msg;
    }

    public int code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public String msg() {
        return msg;
    }
}
