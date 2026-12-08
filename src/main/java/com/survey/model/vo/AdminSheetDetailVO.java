package com.survey.model.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 管理端答卷详情（方案 §6.2 / FR-13；验收 DM-13）。
 *
 * <p>带提交人与耗时；{@code answers[]} 复用 {@link AnswerItemVO}，按 question.sort_order +
 * option.sort_order 还原文案（§4.3）。
 */
public class AdminSheetDetailVO {

    private Long sheetId;
    private Long surveyId;
    private String surveyTitle;
    private Long submitterId;
    private String submitterName;
    private String submitTime;
    private Integer durationSec;
    private List<AnswerItemVO> answers = new ArrayList<>();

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

    public List<AnswerItemVO> getAnswers() {
        return answers;
    }

    public void setAnswers(List<AnswerItemVO> answers) {
        this.answers = answers;
    }
}
