package com.survey.model.vo;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

/**
 * 管理端问卷行（方案 §6.2 / FR-07；验收 DM-08 / DM-09 / DM-10）。
 *
 * <p>比前台 {@link SurveyVO} 多带状态、创建人与两个计数，并在服务端把 §4.3 的判定结果算好透出：
 * <ul>
 *   <li>{@code typeLocked}：该卷题目是否已锁定 —— <b>已离开草稿</b>（需求书 §4.3「已发布：题目锁定」）
 *       <b>或</b>已有答卷（FR-12/BR-10）即为 true；true 时不能加题/加选项/移序/改题型，删除只能逻辑删除，
 *       题干与选项文案照常可改（DM-12）。前端据此置灰按钮；</li>
 *   <li>{@code publishable}：当前是否满足发布条件（DM-09），前端据此把「发布」按钮置灰，
 *       但服务端 publish 仍会重跑 {@code checkPublishable}，前端置灰只是体验。</li>
 * </ul>
 * 判定放在服务端是为了避免前端各抄一份规则、与后端算出不同结果。
 */
public class AdminSurveyVO {

    private Long id;
    private String title;
    private String description;
    private int status;
    private String statusName;
    private long creatorId;
    private String creatorName;
    private int questionCount;
    private int sheetCount;
    private boolean typeLocked;
    private boolean publishable;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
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

    public String getStatusName() {
        return statusName;
    }

    public void setStatusName(String statusName) {
        this.statusName = statusName;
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

    public boolean isTypeLocked() {
        return typeLocked;
    }

    public void setTypeLocked(boolean typeLocked) {
        this.typeLocked = typeLocked;
    }

    public boolean isPublishable() {
        return publishable;
    }

    public void setPublishable(boolean publishable) {
        this.publishable = publishable;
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
