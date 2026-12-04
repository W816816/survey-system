package com.survey.model.dto;

/**
 * 改题入参（方案 §6.2 {@code PUT /api/admin/questions/{id}}；验收 DM-12 / §4.3）。
 *
 * <p>{@code type} 允许出现但服务端按 §4.3 判档：问卷已有答卷时题型锁定，此时提交不同的 type → 40001；
 * 无答卷时才允许改。把判定放在服务端而不是「前端不显示就完事」，是因为 §4.3 是 BR-10 的落地口径，
 * 必须能被接口直接测出来（DM-12 的测试锚点就打在这里）。
 */
public class QuestionUpdateDTO {

    private Integer type;
    private String title;
    private Boolean required;
    private Integer maxChoice;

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
}
