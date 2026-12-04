package cn.edu.sdu.assistant.academic.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record GradeRequest(
        @Size(max = 64, message = "课程代码不能超过64个字符") String courseCode,
        @NotBlank(message = "请填写课程名称") @Size(max = 128, message = "课程名称不能超过128个字符") String courseName,
        @NotBlank(message = "请填写学期") @Pattern(regexp = "^\\d{4}-\\d{4}-[12]$", message = "学期格式应为2025-2026-1或2025-2026-2") String semester,
        Long requirementId,
        @NotNull(message = "请填写学分") @DecimalMin(value = "0.01", message = "学分必须大于0") @Digits(integer = 3, fraction = 2, message = "学分最多保留2位小数") BigDecimal credit,
        @DecimalMin(value = "0", message = "百分制成绩不能小于0") @DecimalMax(value = "100", message = "百分制成绩不能大于100") @Digits(integer = 3, fraction = 2, message = "成绩最多保留2位小数") BigDecimal score,
        @DecimalMin(value = "0", message = "原始绩点不能小于0") @Digits(integer = 3, fraction = 2, message = "原始绩点最多保留2位小数") BigDecimal gradePoint,
        @NotNull(message = "请明确选择是否通过，系统不会根据分数推断") Boolean passed,
        Boolean includedInGpa,
        Boolean confirmed,
        Long sourceAttachmentId
) {
    /** 学期须为 YYYY-YYYY-N，且第二年 = 第一年 + 1，N 只能为 1 或 2。 */
    @AssertTrue(message = "学期后一年应为前一年+1，例如2026-2027-2")
    public boolean isSemesterContinuous() {
        if (semester == null || semester.isBlank()) return true; // 由 @NotBlank 负责
        String value = semester.trim();
        if (!value.matches("\\d{4}-\\d{4}-[12]")) return true; // 格式错误由 @Pattern 单独报错，避免重复
        String[] parts = value.split("-");
        try {
            return Integer.parseInt(parts[1]) == Integer.parseInt(parts[0]) + 1;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
