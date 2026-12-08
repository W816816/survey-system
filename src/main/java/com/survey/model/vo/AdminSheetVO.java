package com.survey.model.vo;

/**
 * 管理端答卷列表行（方案 §6.2 / FR-13；验收 DM-13）。
 *
 * <p>带提交人与耗时：{@code durationSec} 为 NULL 表示未记录（§4.8 口径：超出 0~86400 存 NULL），
 * 前端显示「—」，导出 CSV 时同样留空。
 */
public class AdminSheetVO {

    private Long sheetId;
    private Long surveyId;
    private String surveyTitle;
    private Long submitterId;
    private String submitterName;
    private String submitTime;
    private Integer durationSec;

    public Long getSheetId() {
        return sheetId;
    }

    public void setSheetId(Long sheetId) {
        this.sheetId = sheetId;
    }

    public Long getSurveyId() {
        return surveyId;
    }

    public void setSurveyId(Long surveyId) {
        this.surveyId = surveyId;
    }

    public String getSurveyTitle() {
        return surveyTitle;
    }

    public void setSurveyTitle(String surveyTitle) {
        this.surveyTitle = surveyTitle;
    }

    public Long getSubmitterId() {
        return submitterId;
    }

    public void setSubmitterId(Long submitterId) {
        this.submitterId = submitterId;
    }

    public String getSubmitterName() {
        return submitterName;
    }

    public void setSubmitterName(String submitterName) {
        this.submitterName = submitterName;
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
