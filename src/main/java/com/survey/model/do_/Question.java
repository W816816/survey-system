package com.survey.model.do_;

/**
 * question 表对象（需求书 §6.3、建表脚本）。
 *
 * <p>{@code type} 是 DDL 里的 TINYINT：1=单选 2=多选 3=填空（Constants.Q_TYPE_*，评审项 L-a 已对齐）。
 * {@code maxChoice} 为 NULL 表示多选不限（BR-08）。
 */
public class Question {

    private Long id;
    private long surveyId;
    private int type;
    private String title;
    private int isRequired;
    private int sortOrder;
    private Integer maxChoice;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getSurveyId() {
        return surveyId;
    }

    public void setSurveyId(long surveyId) {
        this.surveyId = surveyId;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getIsRequired() {
        return isRequired;
    }

    public void setIsRequired(int isRequired) {
        this.isRequired = isRequired;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Integer getMaxChoice() {
        return maxChoice;
    }

    public void setMaxChoice(Integer maxChoice) {
        this.maxChoice = maxChoice;
    }
}
