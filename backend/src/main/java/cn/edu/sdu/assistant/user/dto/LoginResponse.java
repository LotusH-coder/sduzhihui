package cn.edu.sdu.assistant.user.dto;

/** 登录与刷新令牌轮换的统一响应：访问令牌 + 刷新令牌 + 用户信息 */
public record LoginResponse(String token, String refreshToken, Long userId, String studentNo,
                            String displayName, String role, long expiresInSeconds) {}
