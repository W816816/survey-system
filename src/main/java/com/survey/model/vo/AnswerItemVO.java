package com.survey.model.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 回看页的单题答案（SheetDetailVO.answers[] 的元素）。
 *
 * <p>选择题给出全部选项与 {@code chosen} 标记；填空题给 {@code textValue}。
 * 题干按提交当时的题目行还原（含逻辑删除的题，§4.3）。
 */
public class AnswerItemVO {

    private Long questionId;
    private int type;
    private String title;
    private int sortOrder;
    private boolean required;
    private String textValue;
    private List<AnswerOptionVO> options = new ArrayList<>();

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

    public String getTextValue() {
        return textValue;
    }

    public void setTextValue(String textValue) {
        this.textValue = textValue;
    }

    public List<AnswerOptionVO> getOptions() {
        return options;
    }

    public void setOptions(List<AnswerOptionVO> options) {
        this.options = options;
    }
}
