package com.survey.model.dto;

/**
 * 选项入参（方案 §6.2 {@code POST/PUT /api/admin/options...}；验收 DM-12 / §4.3）。
 *
 * <p>只有文案：§4.3 第二档下选项「可改的只有 content」，序号由服务端按 FR-11 重排，不接受前端提交。
 */
public class OptionFormDTO {

    private String content;

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
