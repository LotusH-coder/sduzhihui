package cn.edu.sdu.assistant.academic.dto;

import java.math.BigDecimal;
import java.util.List;

public record AcademicCalculation(
        BigDecimal requiredCredits,
        BigDecimal earnedCredits,
        BigDecimal satisfiedCredits,
        BigDecimal remainingCredits,
        BigDecimal weightedScore,
        BigDecimal weightedGradePoint,
        long unclassifiedCount,
        List<RequirementProgress> requirements,
        List<SemesterMetric> trends
) {
}
