package cn.edu.sdu.assistant.assessment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 学院审核结果：decision 仅支持 APPROVED / REJECTED。
 */
public record AssessmentReviewRequest(
        @NotBlank(message = "请选择审核结果") String decision,
        @Size(max = 500, message = "审核意见不能超过500个字符") String comment,
        @Size(max = 64, message = "审核人不能超过64个字符") String reviewer
) {
}
