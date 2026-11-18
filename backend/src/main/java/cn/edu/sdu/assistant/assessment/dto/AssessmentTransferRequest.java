package cn.edu.sdu.assistant.assessment.dto;

import jakarta.validation.constraints.Size;

/** 转交待审记录：目标审核员必须负责该学生所在学院 */
public record AssessmentTransferRequest(
        Long toUserId,
        @Size(max = 500, message = "备注不能超过500个字符") String remark
) {
}
