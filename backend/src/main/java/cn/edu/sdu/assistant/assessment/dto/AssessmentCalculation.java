package cn.edu.sdu.assistant.assessment.dto;

import java.math.BigDecimal;
import java.util.List;

public record AssessmentCalculation(
        BigDecimal physicalScore,
        BigDecimal artScore,
        BigDecimal laborScore,
        BigDecimal innovationScore,
        BigDecimal abilityScore,
        BigDecimal comprehensiveScore,
        MoralScore moral,
        List<CategoryScore> categories
) {
}
