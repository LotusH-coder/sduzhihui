package cn.edu.sdu.assistant.user.dto;

/** 退出登录：撤销当前刷新令牌，使其失效 */
public record LogoutRequest(String refreshToken) {}
