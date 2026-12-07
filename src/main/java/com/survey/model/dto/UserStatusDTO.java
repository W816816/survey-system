package com.survey.model.dto;

/**
 * 管理员启用/禁用用户入参（FR-17、DM-16）：status 只允许 0（禁用）或 1（启用）。
 */
public class UserStatusDTO {

    private Integer status;

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
