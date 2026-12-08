package com.survey.model.dto;

import java.util.List;

/**
 * 单题答案（方案 §6.1 的 {@code {questionId,optionIds[],textValue}}）。
 *
 * <p>单选/多选填 {@code optionIds}；填空题填 {@code textValue}。服务端按题目题型决定读哪个字段，
 * 传错方向的字段（多选题带 textValue）会被忽略而不是报错。
 */
public class AnswerItemDTO {

    private Long questionId;
    private List<Long> optionIds;
    private String textValue;

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
    }

    public List<Long> getOptionIds() {
        return optionIds;
    }

    public void setOptionIds(List<Long> optionIds) {
        this.optionIds = optionIds;
    }

    public String getTextValue() {
        return textValue;
    }

    public void setTextValue(String textValue) {
        this.textValue = textValue;
    }
}
