package com.survey.model.dto;

/**
 * 管理员新增用户入参（FR-17、DM-16、方案 §6.2）。
 */
public class UserCreateDTO {

    private String username;
    private String password;
    private String role;
    private Boolean canPublish;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public Boolean getCanPublish() {
        return canPublish;
    }

    public void setCanPublish(Boolean canPublish) {
        this.canPublish = canPublish;
    }
}
