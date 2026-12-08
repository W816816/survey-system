package com.survey.model.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 单份答卷回看（方案 §6.1 的 {@code SheetDetailVO{survey,answers[]}}，只读）。
 *
 * <p>鉴权：登录且必须是本人答卷，否则 404（不泄露存在性，§6.1 M3）。
 * {@code sheetId / submitTime / durationSec} 是回看页的元信息，属于 §6.1 草案之上的补充字段。
 */
public class SheetDetailVO {

    private SurveyVO survey;
    private Long sheetId;
    private String submitTime;
    private Integer durationSec;
    private List<AnswerItemVO> answers = new ArrayList<>();

    public SurveyVO getSurvey() {
        return survey;
    }

    public void setSurvey(SurveyVO survey) {
        this.survey = survey;
    }

    public Long getSheetId() {
        return sheetId;
    }

    public void setSheetId(Long sheetId) {
        this.sheetId = sheetId;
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
