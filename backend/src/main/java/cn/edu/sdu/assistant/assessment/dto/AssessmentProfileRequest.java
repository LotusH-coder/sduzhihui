package cn.edu.sdu.assistant.assessment.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record AssessmentProfileRequest(
        @NotNull(message = "请填写学年")
        @Pattern(regexp = "^\\d{4}-\\d{4}$", message = "学年格式应为2026-2027")
        String academicYear,
        @NotNull(message = "请填写体测是否达标")
        Boolean physicalTestPassed,
        @DecimalMin(value = "0", message = "德育扣分不能小于0")
        @DecimalMax(value = "70", message = "德育扣分不能大于70")
        @Digits(integer = 2, fraction = 2, message = "德育扣分最多保留2位小数")
        BigDecimal moralDeduction,
        @DecimalMin(value = "0", message = "同学互评不能小于0")
        @DecimalMax(value = "10", message = "同学互评不能大于10")
        @Digits(integer = 2, fraction = 2, message = "同学互评最多保留2位小数")
        BigDecimal moralPeerReview,
        @DecimalMin(value = "0", message = "教师评议不能小于0")
        @DecimalMax(value = "20", message = "教师评议不能大于20")
        @Digits(integer = 2, fraction = 2, message = "教师评议最多保留2位小数")
        BigDecimal moralTeacherReview
) {
}
