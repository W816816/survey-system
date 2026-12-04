package com.survey.common;

import com.fasterxml.jackson.databind.ObjectMapper;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;

/**
 * 拦截器里直接写统一响应体（拦截器发生在 ControllerAdvice 之前，异常交不出去）。
 */
public class ResponseWriter {

    private final ObjectMapper mapper = new ObjectMapper();

    public void write(HttpServletResponse response, ErrorCode code, String msg) {
        write(response, code.code(), msg == null ? code.msg() : msg, code.httpStatus());
    }

    public void write(HttpServletResponse response, int code, String msg, int httpStatus) {
        response.setStatus(httpStatus);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        try (PrintWriter out = response.getWriter()) {
            out.write(mapper.writeValueAsString(ApiResult.fail(code, msg)));
            out.flush();
        } catch (IOException ignored) {
            // 客户端已断开，无需处理
        }
    }
}
