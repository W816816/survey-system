package com.survey.model.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 题目呈现体（方案 §6.1 的 {@code AnswerPageVO.questions[]}）。
 *
 * <p>{@code type} 直接透出 DDL 的 TINYINT（1 单选 / 2 多选 / 3 填空，评审项 L-a），
 * 前端 constants.js 有同名映射，据此渲染 radio / checkbox / textarea（FR-04）。
 * {@code maxChoice} 为 NULL 表示多选不限（BR-08），前端达上限后置灰并提示「最多选 N 项」（§1.4、L3）。
 */
public class QuestionVO {

    private Long id;
    private int type;
    private String title;
    private boolean required;
    private int sortOrder;
    private Integer maxChoice;
    private List<OptionVO> options = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean required) {
        this.required = required;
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

    public List<OptionVO> getOptions() {
        return options;
    }

    public void setOptions(List<OptionVO> options) {
        this.options = options;
    }
}
