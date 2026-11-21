package cn.edu.sdu.assistant.user.dto;

import jakarta.validation.constraints.NotBlank;

/** 启用或停用学生账号：ACTIVE 启用 / DISABLED 停用 */
public record AdminUserStatusRequest(@NotBlank(message = "请选择状态") String status) {
}
