package com.xingchen.coffeeshop.common;

import com.fasterxml.jackson.annotation.JsonIgnore;

public class LoginUser {

    //已登录的用户信息
    private Long id;
    private String username;
    private String nickname;
    private String phone;
    private String role;//staff admin customer
    private int sessionVersion;

    public LoginUser() {
    }

    public LoginUser(Long id, String username, String nickname, String phone, String role) {
        this.id = id;
        this.username = username;
        this.nickname = nickname;
        this.phone = phone;
        this.role = role;
    }

    @JsonIgnore
    public int getSessionVersion() {
        return sessionVersion;
    }

    public void setSessionVersion(int sessionVersion) {
        this.sessionVersion = sessionVersion;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
