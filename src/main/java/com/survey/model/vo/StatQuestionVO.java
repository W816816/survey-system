package com.survey.model.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 单题统计结果（方案 §4.9、§6.2、§9 第 6 步；验收 DM-15）。
 *
 * <p>单选与多选题填充 {@code options}；填空题填充 {@code texts}（非空原文列表）。
 * 若题目已被逻辑删除但仍被有效答卷引用，{@code deleted} 为 true 且 {@code title} 已追加「（已删除）」标注（§4.3）。
 */
public class StatQuestionVO {

    private Long questionId;
    private int type;
    private String title;
    private int sortOrder;
    private boolean required;
    private boolean deleted;
    private int answeredCount;
    private List<StatOptionVO> options = new ArrayList<>();
    private List<String> texts = new ArrayList<>();

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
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

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean required) {
        this.required = required;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public int getAnsweredCount() {
        return answeredCount;
    }

    public void setAnsweredCount(int answeredCount) {
        this.answeredCount = answeredCount;
    }

    public List<StatOptionVO> getOptions() {
        return options;
    }

    public void setOptions(List<StatOptionVO> options) {
        this.options = options;
    }

    public List<String> getTexts() {
        return texts;
    }

    public void setTexts(List<String> texts) {
        this.texts = texts;
    }
}
