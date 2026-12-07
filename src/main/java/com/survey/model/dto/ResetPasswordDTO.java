package com.survey.model.dto;

/**
 * 管理员重置密码入参（FR-17、DM-16、方案 §4.6）：新密码长度 8~32，BCrypt 存入且绝不回显。
 */
public class ResetPasswordDTO {

    private String password;

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
