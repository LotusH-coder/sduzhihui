package cn.edu.sdu.assistant.assessment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AssessmentRecordRequest(
        @NotNull(message = "请填写学年")
        @Pattern(regexp = "^\\d{4}-\\d{4}$", message = "学年格式应为2026-2027")
        String academicYear,
        @NotBlank(message = "请选择素养类别") String categoryCode,
        @NotBlank(message = "请选择基础/成果部分") String sectionCode,
        @NotBlank(message = "请选择计分项目") String itemCode,
        String levelCode,
        Boolean lecture,
        String roleCode,
        String awardCode,
        Integer teamIndex,
        @DecimalMin(value = "0.01", message = "数量必须大于0")
        @Digits(integer = 6, fraction = 2, message = "数量最多保留2位小数")
        BigDecimal quantity,
        @Size(max = 128, message = "项目名称不能超过128个字符") String groupKey,
        @DecimalMin(value = "0", message = "认定分不能小于0")
        @Digits(integer = 3, fraction = 2, message = "认定分最多保留2位小数")
        BigDecimal reviewScore,
        String status,
        Long evidenceAttachmentId,
        @Size(max = 500, message = "备注不能超过500个字符") String note
) {
}
