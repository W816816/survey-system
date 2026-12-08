package com.survey.model.dto;

import java.util.List;

/**
 * 答卷提交入参（方案 §6.1：POST /api/surveys/{id}/answers，验收 DM-04~DM-06）。
 *
 * <p>{@code durationSec} 是前端按 §4.8 口径算出的作答耗时；0~86400 之外的值后端存 NULL，
 * 不参与校验失败（耗时只是加分项，不能挡提交）。
 */
public class SubmitAnswerDTO {

    private List<AnswerItemDTO> answers;
    private Integer durationSec;

    public List<AnswerItemDTO> getAnswers() {
        return answers;
    }

    public void setAnswers(List<AnswerItemDTO> answers) {
        this.answers = answers;
    }

    public Integer getDurationSec() {
        return durationSec;
    }

    public void setDurationSec(Integer durationSec) {
        this.durationSec = durationSec;
    }
}
