package cn.edu.sdu.assistant.assessment;

import cn.edu.sdu.assistant.assessment.dto.AssessmentCalculation;
import cn.edu.sdu.assistant.assessment.entity.AssessmentProfile;
import cn.edu.sdu.assistant.assessment.entity.AssessmentRecord;
import cn.edu.sdu.assistant.assessment.service.AssessmentCalculator;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AssessmentCalculatorTest {

    @Test
    void fixedLaborItemsScore() {
        assertDecimal("3.00", AssessmentCalculator.score(record("LABOR_SOCIAL_WORK", "LABOR", "BASE", null)));
        assertDecimal("10.00", AssessmentCalculator.score(record("LABOR_VETERAN", "LABOR", "ACHIEVEMENT", null)));
    }

    @Test
    void physicalBaseCapsAtNineAndIsZeroWhenTestFails() {
        AssessmentRecord first = record("PHYSICAL_ACTIVITY", "PHYSICAL", "BASE", "6");
        AssessmentRecord second = record("PHYSICAL_ACTIVITY", "PHYSICAL", "BASE", "6");
        AssessmentRecord achievement = record("PHYSICAL_COMPETITION", "PHYSICAL", "ACHIEVEMENT", "6");

        AssessmentCalculation passed = AssessmentCalculator.calculate(
                List.of(first, second, achievement), profile(true), null);
        assertDecimal("9.00", passed.categories().stream()
                .filter(item -> "PHYSICAL".equals(item.code())).findFirst().orElseThrow().baseScore());
        assertDecimal("15.00", passed.physicalScore());
        assertDecimal("15.00", passed.abilityScore());

        AssessmentCalculation failed = AssessmentCalculator.calculate(
                List.of(first, second, achievement), profile(false), null);
        assertDecimal("6.00", failed.physicalScore());
    }

    @Test
    void lectureBaseUsesConfirmedCollegeAndSchoolScoresOnly() {
        assertDecimal("0.50", AssessmentCalculator.score(activity("COLLEGE", true)));
        assertDecimal("1.00", AssessmentCalculator.score(activity("SCHOOL", true)));
        assertThrows(BusinessException.class, () -> AssessmentCalculator.score(activity("PROVINCIAL", true)));
        assertDecimal("4.00", AssessmentCalculator.score(activity("PROVINCIAL", false)));
    }

    @Test
    void achievementTakesHighestSingleScore() {
        AssessmentRecord lower = record("PHYSICAL_COMPETITION", "PHYSICAL", "ACHIEVEMENT", "3.75");
        AssessmentRecord higher = record("PHYSICAL_COMPETITION", "PHYSICAL", "ACHIEVEMENT", "6");
        AssessmentRecord art = record("ART_COMPETITION", "ART", "ACHIEVEMENT", "4.5");

        AssessmentCalculation result = AssessmentCalculator.calculate(
                List.of(lower, higher, art), profile(true), null);
        assertDecimal("6.00", result.physicalScore());
        assertDecimal("4.50", result.artScore());
    }

    @Test
    void physicalGradeSchemeUsesSchoolValuesAndCollegeHalf() {
        AssessmentRecord schoolIndividual = competition("PHYSICAL_COMPETITION", "SCHOOL", "INDIVIDUAL", "GRADE_SECOND");
        AssessmentRecord schoolTeam = competition("PHYSICAL_COMPETITION", "SCHOOL", "TEAM", "GRADE_SECOND");
        AssessmentRecord collegeIndividual = competition("PHYSICAL_COMPETITION", "COLLEGE", "INDIVIDUAL", "GRADE_SECOND");
        AssessmentRecord collegeTeam = competition("PHYSICAL_COMPETITION", "COLLEGE", "TEAM", "GRADE_SECOND");

        assertDecimal("0.30", AssessmentCalculator.score(schoolIndividual));
        assertDecimal("0.50", AssessmentCalculator.score(schoolTeam));
        assertDecimal("0.15", AssessmentCalculator.score(collegeIndividual));
        assertDecimal("0.25", AssessmentCalculator.score(collegeTeam));
    }

    @Test
    void laborBaseVolunteerBonusAndOverallCap() {
        AssessmentRecord social = record("LABOR_SOCIAL_WORK", "LABOR", "BASE", "3");
        AssessmentRecord practice = record("LABOR_PRACTICE", "LABOR", "BASE", "3");
        AssessmentRecord volunteer = record("LABOR_VOLUNTEER", "LABOR", "BASE", "4");
        AssessmentRecord career = record("LABOR_CAREER_BASE", "LABOR", "BASE", "3");
        AssessmentRecord dorm = record("LABOR_DORM_BASE", "LABOR", "BASE", "3");

        AssessmentCalculation result = AssessmentCalculator.calculate(
                List.of(social, practice, volunteer, career, dorm), profile(true), null);
        assertDecimal("15.00", result.categories().stream()
                .filter(item -> "LABOR".equals(item.code())).findFirst().orElseThrow().baseScore());
        assertDecimal("15.00", result.laborScore());

        AssessmentRecord hours = record("LABOR_VOLUNTEER", "LABOR", "BASE", null);
        hours.setQuantity(new BigDecimal("30"));
        assertDecimal("4.00", AssessmentCalculator.score(hours));
    }

    @Test
    void laborAchievementUsesHighestSocialHonorAndCapsAtTen() {
        AssessmentRecord socialLow = record("LABOR_SOCIAL_HONOR", "LABOR", "ACHIEVEMENT", "4");
        AssessmentRecord socialHigh = record("LABOR_SOCIAL_HONOR", "LABOR", "ACHIEVEMENT", "8.5");
        AssessmentRecord practice = record("LABOR_PRACTICE_TEAM", "LABOR", "ACHIEVEMENT", "4");
        AssessmentRecord career = record("LABOR_CAREER_AWARD", "LABOR", "ACHIEVEMENT", "4");

        AssessmentCalculation result = AssessmentCalculator.calculate(
                List.of(socialLow, socialHigh, practice, career), profile(true), null);
        assertDecimal("10.00", result.categories().stream()
                .filter(item -> "LABOR".equals(item.code())).findFirst().orElseThrow().achievementScore());
    }

    @Test
    void innovationBaseCapsAtFiveAndDeduplicatesProject() {
        AssessmentRecord duplicateLow = record("INNOVATION_COMPETITION_BASE", "INNOVATION", "BASE", "3");
        duplicateLow.setGroupKey("蓝桥杯");
        AssessmentRecord duplicateHigh = record("INNOVATION_COMPETITION_BASE", "INNOVATION", "BASE", "5");
        duplicateHigh.setGroupKey("蓝桥杯");
        AssessmentRecord other = record("INNOVATION_PROJECT", "INNOVATION", "BASE", "4");

        AssessmentCalculation result = AssessmentCalculator.calculate(
                List.of(duplicateLow, duplicateHigh, other), profile(true), null);
        assertDecimal("5.00", result.innovationScore());
    }

    @Test
    void innovationBreakthroughTakesModuleMaxAndCapsTotalAtForty() {
        AssessmentRecord research = record("INNOVATION_RESEARCH", "INNOVATION", "ACHIEVEMENT", "30");
        AssessmentRecord competition = record("INNOVATION_COMPETITION_BREAKTHROUGH", "INNOVATION", "ACHIEVEMENT", "20");
        AssessmentRecord international = record("INNOVATION_INTERNATIONAL", "INNOVATION", "ACHIEVEMENT", "5");

        AssessmentCalculation result = AssessmentCalculator.calculate(
                List.of(research, competition, international), profile(true), null);
        assertDecimal("40.00", result.categories().stream()
                .filter(item -> "INNOVATION".equals(item.code())).findFirst().orElseThrow().achievementScore());
        assertDecimal("40.00", result.innovationScore());
    }

    @Test
    void moralGradeBoundaries() {
        assertEquals("优秀", AssessmentCalculator.moral(profile(10, 10, 20)).grade());
        assertEquals("良好", AssessmentCalculator.moral(profile(20, 10, 20)).grade());
        assertEquals("合格", AssessmentCalculator.moral(profile(40, 10, 20)).grade());
        assertEquals("不合格", AssessmentCalculator.moral(profile(40.01, 10, 20)).grade());
        assertDecimal("90.00", AssessmentCalculator.moral(profile(10, 10, 20)).score());
    }

    @Test
    void comprehensiveScoreUsesNinetyPercentAcademicAndTenPercentAbility() {
        AssessmentRecord labor = record("LABOR_SOCIAL_WORK", "LABOR", "BASE", "15");
        AssessmentRecord innovation = record("INNOVATION_PROJECT", "INNOVATION", "BASE", "5");
        AssessmentCalculation result = AssessmentCalculator.calculate(
                List.of(labor, innovation), profile(true), new BigDecimal("90"));
        assertDecimal("20.00", result.abilityScore());
        assertDecimal("83.00", result.comprehensiveScore());

        AssessmentCalculation withoutAcademic = AssessmentCalculator.calculate(
                List.of(labor, innovation), profile(true), null);
        assertNull(withoutAcademic.comprehensiveScore());
    }

    @Test
    void competitionBaseAppliesClassCoefficientAndTeamHalving() {
        AssessmentRecord aPlus = competitionBase("A_PLUS", "NATIONAL_1", "R1_3", 1);
        AssessmentRecord aMinus = competitionBase("A_MINUS", "NATIONAL_1", "R1_3", 1);
        AssessmentRecord secondTeam = competitionBase("A", "NATIONAL_1", "R1_3", 2);
        AssessmentRecord outOfRank = competitionBase("D", "NATIONAL_1", "R4_5", 1);

        assertDecimal("5.00", AssessmentCalculator.score(aPlus));
        assertDecimal("3.33", AssessmentCalculator.score(aMinus));
        assertDecimal("2.50", AssessmentCalculator.score(secondTeam));
        assertDecimal("0.00", AssessmentCalculator.score(outOfRank));
    }

    private AssessmentRecord activity(String level, boolean lecture) {
        AssessmentRecord record = record("PHYSICAL_ACTIVITY", "PHYSICAL", "BASE", null);
        record.setLevelCode(level);
        record.setLecture(lecture);
        return record;
    }

    private AssessmentRecord competition(String item, String level, String role, String award) {
        AssessmentRecord record = record(item, item.startsWith("PHYSICAL") ? "PHYSICAL" : "ART", "ACHIEVEMENT", null);
        record.setLevelCode(level);
        record.setRoleCode(role);
        record.setAwardCode(award);
        return record;
    }

    private AssessmentRecord competitionBase(String className, String award, String rank, int teamIndex) {
        AssessmentRecord record = record("INNOVATION_COMPETITION_BASE", "INNOVATION", "BASE", null);
        record.setLevelCode(className);
        record.setAwardCode(award);
        record.setRoleCode(rank);
        record.setTeamIndex(teamIndex);
        return record;
    }

    private AssessmentRecord record(String item, String category, String section, String score) {
        AssessmentRecord record = new AssessmentRecord();
        record.setId((long) (Math.random() * 1000000));
        record.setUserId(1L);
        record.setAcademicYear("2026-2027");
        record.setCategoryCode(category);
        record.setSectionCode(section);
        record.setItemCode(item);
        record.setTeamIndex(1);
        record.setStatus("CONFIRMED");
        record.setScore(score == null ? null : new BigDecimal(score));
        return record;
    }

    private AssessmentProfile profile(boolean physicalPassed) {
        AssessmentProfile profile = new AssessmentProfile();
        profile.setPhysicalTestPassed(physicalPassed);
        profile.setMoralDeduction(new BigDecimal("0"));
        profile.setMoralPeerReview(new BigDecimal("0"));
        profile.setMoralTeacherReview(new BigDecimal("0"));
        return profile;
    }

    private AssessmentProfile profile(double deduction, double peer, double teacher) {
        AssessmentProfile profile = profile(true);
        profile.setMoralDeduction(new BigDecimal(String.valueOf(deduction)));
        profile.setMoralPeerReview(new BigDecimal(String.valueOf(peer)));
        profile.setMoralTeacherReview(new BigDecimal(String.valueOf(teacher)));
        return profile;
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "expected " + expected + " but got " + actual);
    }
}
