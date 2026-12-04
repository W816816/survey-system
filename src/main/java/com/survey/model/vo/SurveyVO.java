package com.survey.model.vo;

/**
 * 前台问卷条目（方案 §6.1：{@code Page<SurveyVO{id,title,description,submitted}}>）。
 *
 * <p>{@code submitted} 即 FR-02/DM-02 的「已完成」标记，来自 LEFT JOIN answer_sheet；
 * {@code sheetId} 一并带出，前端可直接跳 {@code /result/:sheetId} 回看（FR-06、BR-11）。
 * 游客（未登录）恒为 submitted=false、sheetId=null。
 */
public class SurveyVO {

    private Long id;
    private String title;
    private String description;
    private int questionCount;
    private boolean submitted;
    private Long sheetId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(int questionCount) {
        this.questionCount = questionCount;
    }

    public boolean isSubmitted() {
        return submitted;
    }

    public void setSubmitted(boolean submitted) {
        this.submitted = submitted;
    }

    public Long getSheetId() {
        return sheetId;
    }

    public void setSheetId(Long sheetId) {
        this.sheetId = sheetId;
    }
}
