package com.survey.model.vo;

/**
 * 提交成功回执（方案 §6.1 的出参 {@code {sheetId}}）：前端拿它跳 /result/:sheetId（DM-03、FR-06）。
 */
public class SubmitAnswerVO {

    private Long sheetId;

    public SubmitAnswerVO() {
    }

    public SubmitAnswerVO(Long sheetId) {
        this.sheetId = sheetId;
    }

    public Long getSheetId() {
        return sheetId;
    }

    public void setSheetId(Long sheetId) {
        this.sheetId = sheetId;
    }
}
