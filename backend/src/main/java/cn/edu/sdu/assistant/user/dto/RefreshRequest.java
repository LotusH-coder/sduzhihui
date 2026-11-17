package cn.edu.sdu.assistant.user.dto;

import jakarta.validation.constraints.NotBlank;

/** 刷新访问令牌请求 */
public record RefreshRequest(@NotBlank(message = "缺少刷新令牌") String refreshToken) {}
