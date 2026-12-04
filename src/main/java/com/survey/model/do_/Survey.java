package com.survey.model.do_;

import java.time.LocalDateTime;

/**
 * survey 表对象（需求书 §6.2、建表脚本）。
 *
 * <p>{@code status}：0=草稿 1=已发布 2=已关闭（方案 §4.3 状态机）；{@code isDeleted} 为逻辑删除位。
 * 前台浏览只放行 status=1 且 is_deleted=0（BR-03）。
 */
public class Survey {

    private Long id;
    private String title;
    private String description;
    private int status;
    private long creatorId;
    private LocalDateTime createTime;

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

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
