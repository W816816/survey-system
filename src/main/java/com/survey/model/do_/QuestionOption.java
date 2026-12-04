package com.survey.model.do_;

/**
 * question_option 表对象（需求书 §6.3、建表脚本）。{@code sortOrder} 决定 A/B/C/D 顺序。
 */
public class QuestionOption {

    private Long id;
    private long questionId;
    private String content;
    private int sortOrder;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(long questionId) {
        this.questionId = questionId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }
}
