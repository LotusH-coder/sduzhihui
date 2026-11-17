package cn.edu.sdu.assistant.user.dto;
import jakarta.validation.constraints.NotBlank;
public record LoginRequest(@NotBlank(message="请输入学号") String studentNo, @NotBlank(message="请输入密码") String password) {}

