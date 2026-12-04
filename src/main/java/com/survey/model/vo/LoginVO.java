package com.survey.model.vo;

/**
 * 登录成功返回（方案 §6.1：{uid,role,canPublish}）。绝不含 password 字段（DM-01、BR-02）。
 */
public class LoginVO {

    private Long uid;
    private String role;
    private boolean canPublish;

    public LoginVO() {
    }

    public LoginVO(Long uid, String role, boolean canPublish) {
        this.uid = uid;
        this.role = role;
        this.canPublish = canPublish;
    }

    public Long getUid() {
        return uid;
    }

    public void setUid(Long uid) {
        this.uid = uid;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public boolean isCanPublish() {
        return canPublish;
    }

    public void setCanPublish(boolean canPublish) {
        this.canPublish = canPublish;
    }
}
