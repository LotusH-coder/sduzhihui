package cn.edu.sdu.assistant.assessment.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 批量分配待审记录给某个审核员 */
public record AssessmentAssignRequest(
        @NotEmpty(message = "请选择要分配的待审记录") List<Long> recordIds,
        @NotNull(message = "请选择处理人") Long assigneeId,
        @Size(max = 500, message = "备注不能超过500个字符") String remark
) {
}
