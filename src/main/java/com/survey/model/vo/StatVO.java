package com.survey.model.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 问卷统计结果（方案 §4.9、§6.2、§9 第 6 步；验收 DM-15）。
 *
 * <p>{@code sheetCount} 为该问卷的有效答卷总数，同时作为单选/多选各选项占比的分母（BR-12）。
 */
public class StatVO {

    private Long surveyId;
    private String title;
    private String description;
    private int status;
    private String statusName;
    private int sheetCount;
    private List<StatQuestionVO> questions = new ArrayList<>();

    public Long getSurveyId() {
        return surveyId;
    }

    public void setSurveyId(Long surveyId) {
        this.surveyId = surveyId;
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

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public String getStatusName() {
        return statusName;
    }

    public void setStatusName(String statusName) {
        this.statusName = statusName;
    }

    public int getSheetCount() {
        return sheetCount;
    }

    public void setSheetCount(int sheetCount) {
        this.sheetCount = sheetCount;
    }

    public List<StatQuestionVO> getQuestions() {
        return questions;
    }

    public void setQuestions(List<StatQuestionVO> questions) {
        this.questions = questions;
    }
}
