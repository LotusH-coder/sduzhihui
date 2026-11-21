package cn.edu.sdu.assistant.user.dto;

import java.time.LocalDateTime;

/** 管理员学生账号视图：含学院名称与启用状态 */
public record AdminUserView(Long id, String studentNo, String displayName, String role,
                            Long collegeId, String collegeName, String status, LocalDateTime createdAt) {
}
