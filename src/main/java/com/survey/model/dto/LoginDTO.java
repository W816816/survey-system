package com.survey.model.dto;

/**
 * 登录入参（方案 §6.1：POST /api/auth/login {username,password}）。
 */
public class LoginDTO {

    private String username;
    private String password;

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
}
