package cn.edu.sdu.assistant.academic;

import cn.edu.sdu.assistant.academic.dto.AcademicCalculation;
import cn.edu.sdu.assistant.academic.entity.CurriculumRequirement;
import cn.edu.sdu.assistant.academic.entity.GradeRecord;
import cn.edu.sdu.assistant.academic.service.AcademicCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AcademicCalculatorTest {

    @Test
    void deduplicatesRetakeByCodeAndUsesLatestSemester() {
        CurriculumRequirement requirement = requirement(1, "4");
        GradeRecord first = grade(1, "sd030001", "数据结构", "2024-2025-1", 1L, "4", "80", "3.0", true);
        GradeRecord retake = grade(2, "SD030001", "数据结构（双语）", "2025-2026-1", 1L, "4", "90", "4.0", true);

        AcademicCalculation result = AcademicCalculator.calculate(List.of(first, retake), List.of(requirement));

        assertDecimal("4.00", result.earnedCredits());
        assertDecimal("4.00", result.satisfiedCredits());
        assertDecimal("90.00", result.weightedScore());
        assertDecimal("4.00", result.weightedGradePoint());
        assertEquals(1, result.trends().size());
        assertEquals("2025-2026-1", result.trends().getFirst().semester());
    }

    @Test
    void deduplicatesNormalizedCourseNameWhenCodeIsMissing() {
        CurriculumRequirement requirement = requirement(1, "3");
        GradeRecord first = grade(1, null, " 数据  结构（双语） ", "2024-2025-1", 1L, "3", "70", "2.0", true);
        GradeRecord latest = grade(2, " ", "数据结构(双语)", "2024-2025-2", 1L, "3", "88", "3.5", true);

        AcademicCalculation result = AcademicCalculator.calculate(List.of(first, latest), List.of(requirement));

        assertDecimal("3.00", result.earnedCredits());
        assertDecimal("88.00", result.weightedScore());
        assertEquals(1, result.trends().size());
    }

    @Test
    void creditProgressOnlyCountsConfirmedAndPassedRecords() {
        CurriculumRequirement requirement = requirement(1, "10");
        GradeRecord failed = grade(1, "A", "未通过课程", "2024-2025-1", 1L, "4", "50", null, false);
        GradeRecord unconfirmed = grade(2, "B", "未确认课程", "2024-2025-1", 1L, "3", "95", "4.0", true);
        unconfirmed.setConfirmed(false);
        GradeRecord passed = grade(3, "C", "已通过课程", "2024-2025-1", 1L, "2", "90", "3.0", true);

        AcademicCalculation result = AcademicCalculator.calculate(List.of(failed, unconfirmed, passed), List.of(requirement));

        assertDecimal("2.00", result.earnedCredits());
        assertDecimal("2.00", result.satisfiedCredits());
        assertDecimal("63.33", result.weightedScore());
        assertDecimal("3.00", result.weightedGradePoint());
    }

    @Test
    void capsCategoryCreditsAndDoesNotApplyUnclassifiedCourse() {
        CurriculumRequirement requirement = requirement(1, "2");
        GradeRecord classified = grade(1, "A", "分类课程", "2024-2025-1", 1L, "4", "80", "3.0", true);
        GradeRecord unclassified = grade(2, "B", "未归类课程", "2024-2025-1", null, "3", "90", "4.0", true);

        AcademicCalculation result = AcademicCalculator.calculate(List.of(classified, unclassified), List.of(requirement));

        assertDecimal("7.00", result.earnedCredits());
        assertDecimal("2.00", result.satisfiedCredits());
        assertDecimal("0.00", result.remainingCredits());
        assertDecimal("4.00", result.requirements().getFirst().earnedCredits());
        assertEquals(1, result.unclassifiedCount());
    }

    @Test
    void calculatesScoreAndOriginalGradePointWithSeparateValues() {
        CurriculumRequirement requirement = requirement(1, "20");
        GradeRecord first = grade(1, "A", "课程A", "2024-2025-1", 1L, "2", "80", "3.2", true);
        GradeRecord second = grade(2, "B", "课程B", "2024-2025-1", 1L, "1", "90", "4.0", true);
        GradeRecord passOnly = grade(3, "C", "通过制课程", "2024-2025-1", 1L, "5", null, null, true);
        GradeRecord excluded = grade(4, "D", "不纳入统计", "2024-2025-1", 1L, "10", "0", "0", true);
        excluded.setIncludedInGpa(false);

        AcademicCalculation result = AcademicCalculator.calculate(List.of(first, second, passOnly, excluded), List.of(requirement));

        assertDecimal("83.33", result.weightedScore());
        assertDecimal("3.47", result.weightedGradePoint());
        assertDecimal("18.00", result.earnedCredits());
    }

    @Test
    void buildsMultipleSemesterTrendsAndKeepsMissingMetricsEmpty() {
        CurriculumRequirement requirement = requirement(1, "10");
        GradeRecord first = grade(1, "A", "课程A", "2024-2025-1", 1L, "2", "80", "3.0", true);
        GradeRecord second = grade(2, "B", "课程B", "2024-2025-2", 1L, "3", "90", null, true);

        AcademicCalculation result = AcademicCalculator.calculate(List.of(first, second), List.of(requirement));

        assertEquals(2, result.trends().size());
        assertDecimal("2.00", result.trends().get(0).earnedCredits());
        assertDecimal("3.00", result.trends().get(1).earnedCredits());
        assertDecimal("80.00", result.trends().get(0).weightedScore());
        assertDecimal("90.00", result.trends().get(1).weightedScore());
        assertNull(result.trends().get(1).weightedGradePoint());
        assertDecimal("86.00", result.weightedScore());
        assertDecimal("3.00", result.weightedGradePoint());
    }

    private CurriculumRequirement requirement(long id, String requiredCredits) {
        CurriculumRequirement requirement = new CurriculumRequirement();
        requirement.setId(id);
        requirement.setPlanId(1L);
        requirement.setCategoryCode("MAJOR_REQUIRED");
        requirement.setCategoryName("专业必修");
        requirement.setGroupName("专业培养计划");
        requirement.setRequiredCredits(new BigDecimal(requiredCredits));
        requirement.setSortOrder(1);
        return requirement;
    }

    private GradeRecord grade(long id, String code, String name, String semester, Long requirementId,
                              String credit, String score, String gradePoint, boolean passed) {
        GradeRecord grade = new GradeRecord();
        grade.setId(id);
        grade.setUserId(1L);
        grade.setCourseCode(code);
        grade.setCourseName(name);
        grade.setSemester(semester);
        grade.setRequirementId(requirementId);
        grade.setCredit(new BigDecimal(credit));
        grade.setScore(score == null ? null : new BigDecimal(score));
        grade.setGradePoint(gradePoint == null ? null : new BigDecimal(gradePoint));
        grade.setPassed(passed);
        grade.setConfirmed(true);
        grade.setIncludedInGpa(true);
        return grade;
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "expected " + expected + " but got " + actual);
    }
}
