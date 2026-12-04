package com.survey.model.dto;

/**
 * 问卷新建/编辑入参（方案 §6.2、FR-07；验收 DM-08）。
 *
 * <p>只收标题与描述：状态必须由 publish/close/reopen 走状态机（DM-10），不接受前端直接提交 status。
 */
public class SurveyFormDTO {

    private String title;
    private String description;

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
}
