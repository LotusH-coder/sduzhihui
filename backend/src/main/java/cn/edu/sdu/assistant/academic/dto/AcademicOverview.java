package cn.edu.sdu.assistant.academic.dto;

import cn.edu.sdu.assistant.academic.entity.CurriculumCourse;
import cn.edu.sdu.assistant.academic.entity.CurriculumPlan;

import java.math.BigDecimal;
import java.util.List;

public record AcademicOverview(
        CurriculumPlan plan,
        List<CurriculumCourse> limitedCourses,
        List<RequirementProgress> requirements,
        BigDecimal requiredCredits,
        BigDecimal earnedCredits,
        BigDecimal satisfiedCredits,
        BigDecimal remainingCredits,
        BigDecimal weightedScore,
        BigDecimal weightedGradePoint,
        long unclassifiedCount,
        List<SemesterMetric> trends
) {
    public static AcademicOverview of(PlanDetailView detail, AcademicCalculation value) {
        return new AcademicOverview(
                detail == null ? null : detail.plan(),
                detail == null ? List.of() : detail.limitedCourses(),
                value.requirements(), value.requiredCredits(), value.earnedCredits(),
                value.satisfiedCredits(), value.remainingCredits(), value.weightedScore(),
                value.weightedGradePoint(), value.unclassifiedCount(), value.trends());
    }
}
