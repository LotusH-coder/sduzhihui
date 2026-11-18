package cn.edu.sdu.assistant.assessment.dto;

import cn.edu.sdu.assistant.assessment.entity.AssessmentRecord;

/** 学院审核台的待审条目：记录本身 + 学生信息 + 所属学院 + 处理人 + 证明材料文件名 */
public record AssessmentReviewPendingItem(AssessmentRecord record, Long studentUserId, String studentNo,
                                          String studentName, Long collegeId, String collegeName,
                                          Long assigneeId, String assigneeName, String evidenceName) {
}
