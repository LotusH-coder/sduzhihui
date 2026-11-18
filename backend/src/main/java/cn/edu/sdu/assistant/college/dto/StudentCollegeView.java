package cn.edu.sdu.assistant.college.dto;

import java.time.LocalDateTime;

/** 管理员维护学生学院时的学生视图 */
public record StudentCollegeView(Long id, String studentNo, String displayName,
                                 Long collegeId, String collegeName, LocalDateTime createdAt) {
}
