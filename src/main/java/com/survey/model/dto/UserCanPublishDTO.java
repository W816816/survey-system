package com.survey.model.dto;

/**
 * 管理员授予/收回发布权入参（FR-17、DM-16、方案 §4.2）：布尔值映射到 sys_user.can_publish（0/1）。
 */
public class UserCanPublishDTO {

    private Boolean canPublish;

    public Boolean getCanPublish() {
        return canPublish;
    }

    public void setCanPublish(Boolean canPublish) {
        this.canPublish = canPublish;
    }
}
