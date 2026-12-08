package com.survey.model.vo;

/**
 * 我的答卷条目（方案 §6.1 的 {@code MySheetVO{sheetId,surveyTitle,submitTime,durationSec}}）。
 *
 * <p>只读列表（DM-07）：无编辑/删除入口，「查看」跳 /result/:sheetId（FR-06、BR-11）。
 * {@code submitTime} 按 Asia/Shanghai 墙钟格式化（评审项 Z1）。
 */
public class MySheetVO {

    private Long sheetId;
    private String surveyTitle;
    private String submitTime;
    private Integer durationSec;

    public Long getSheetId() {
        return sheetId;
    }

    public void setSheetId(Long sheetId) {
        this.sheetId = sheetId;
    }

    public String getSurveyTitle() {
        return surveyTitle;
    }

    public void setSurveyTitle(String surveyTitle) {
        this.surveyTitle = surveyTitle;
    }

    public String getSubmitTime() {
        return submitTime;
    }

    public void setSubmitTime(String submitTime) {
        this.submitTime = submitTime;
    }

    public Integer getDurationSec() {
        return durationSec;
    }

    public void setDurationSec(Integer durationSec) {
        this.durationSec = durationSec;
    }
}
