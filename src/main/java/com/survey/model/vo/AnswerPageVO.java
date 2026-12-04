package com.survey.model.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 问卷详情 + 答题页数据（方案 §6.1 的 {@code AnswerPageVO{survey,questions[],submitted}}）。
 *
 * <p>{@code submitted=true} 时前端直接跳 {@code /result/:sheetId}（DM-03、FR-03「已提交过则直接跳转结果页」）。
 * {@code closed} 用于 BR-11（已关闭问卷不可作答）：前台详情只放行 status=1，
 * 因此本步 closed 恒为 false，字段先行预留，第 4 步提交校验同样要判。
 * 游客可浏览（§8.2a：游客=未登录会话，可浏览不可作答），此时 submitted=false。
 */
public class AnswerPageVO {

    private SurveyVO survey;
    private List<QuestionVO> questions = new ArrayList<>();
    private boolean submitted;
    private Long sheetId;
    private boolean closed;

    public SurveyVO getSurvey() {
        return survey;
    }

    public void setSurvey(SurveyVO survey) {
        this.survey = survey;
    }

    public List<QuestionVO> getQuestions() {
        return questions;
    }

    public void setQuestions(List<QuestionVO> questions) {
        this.questions = questions;
    }

    public boolean isSubmitted() {
        return submitted;
    }

    public void setSubmitted(boolean submitted) {
        this.submitted = submitted;
    }

    public Long getSheetId() {
        return sheetId;
    }

    public void setSheetId(Long sheetId) {
        this.sheetId = sheetId;
    }

    public boolean isClosed() {
        return closed;
    }

    public void setClosed(boolean closed) {
        this.closed = closed;
    }
}
