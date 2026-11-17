package cn.edu.sdu.assistant.academic.dto;

import java.math.BigDecimal;

public record SemesterMetric(
        String semester,
        BigDecimal earnedCredits,
        BigDecimal weightedScore,
        BigDecimal weightedGradePoint
) {
}
