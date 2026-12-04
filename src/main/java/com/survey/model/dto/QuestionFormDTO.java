package com.survey.model.dto;

import java.util.List;

/**
 * 题目入参（方案 §6.2 批量加题 / 改题；验收 DM-11 / DM-12）。
 *
 * <p>批量新增时每条带 {@code options} 文本数组；改题时选项走独立接口（{@code /api/admin/options/{id}}），
 * 本类的 {@code options} 只在批量新增路径被读取，避免「改题干顺带把选项全替换」这种危险语义
 * ——§4.3 下已有答卷的选项不能物理删除，替换语义会直接破历史。
 *
 * <p>不接受 {@code sortOrder}：序号由服务端按 FR-10/DM-11 分配与重排，前端传了也不认。
 */
public class QuestionFormDTO {

    private Integer type;
    private String title;
    private Boolean required;
    private Integer maxChoice;
    private List<String> options;

    public Integer getType() {
        return type;
    }

    public void setType(Integer type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Boolean getRequired() {
        return required;
    }

    public void setRequired(Boolean required) {
        this.required = required;
    }

    public Integer getMaxChoice() {
        return maxChoice;
    }

    public void setMaxChoice(Integer maxChoice) {
        this.maxChoice = maxChoice;
    }

    public List<String> getOptions() {
        return options;
    }

    public void setOptions(List<String> options) {
        this.options = options;
    }
}
