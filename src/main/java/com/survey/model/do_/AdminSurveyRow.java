package com.survey.model.do_;

import java.time.LocalDateTime;

/**
 * 管理端问卷列表行（方案 §6.2 / FR-07）：在 {@link Survey} 之外多带列表渲染与删除判定所需的三个派生列。
 *
 * <p>{@code sheetCount} 是 §4.3 三档删除规则的唯一判据（有答卷 → 题目/选项只能逻辑删除）；
 * {@code questionCount} 供发布前提示与列表展示（DM-09）。
 */
public class AdminSurveyRow {

    private Long id;
    private String title;
    private String description;
    private int status;
    private long creatorId;
    private String creatorName;
    private int questionCount;
    private int sheetCount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(long creatorId) {
        this.creatorId = creatorId;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }

    public int getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(int questionCount) {
        this.questionCount = questionCount;
    }

    public int getSheetCount() {
        return sheetCount;
    }

    public void setSheetCount(int sheetCount) {
        this.sheetCount = sheetCount;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
