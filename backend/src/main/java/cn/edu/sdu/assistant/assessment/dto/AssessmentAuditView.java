package cn.edu.sdu.assistant.assessment.dto;

import java.time.LocalDateTime;

/** 综测记录的提交与审核留痕，供学生和学院审核账号查看。 */
public record AssessmentAuditView(Long id, String fromStatus, String toStatus, String comment,
                                  String operatorName, LocalDateTime createdAt) {
}
