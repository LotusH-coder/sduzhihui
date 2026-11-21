package cn.edu.sdu.assistant.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 管理员新增学生账号：学号、姓名、学院与初始密码 */
public record AdminUserCreateRequest(
        @NotBlank(message = "请输入学号") String studentNo,
        @NotBlank(message = "请输入姓名") String displayName,
        @NotNull(message = "请选择学院") Long collegeId,
        @NotBlank(message = "请输入初始密码") @Size(min = 6, message = "初始密码至少6位") String password) {
}
