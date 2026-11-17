package cn.edu.sdu.assistant.academic.service;

import cn.edu.sdu.assistant.academic.dto.AcademicCalculation;
import cn.edu.sdu.assistant.academic.dto.RequirementProgress;
import cn.edu.sdu.assistant.academic.dto.SemesterMetric;
import cn.edu.sdu.assistant.academic.entity.CurriculumRequirement;
import cn.edu.sdu.assistant.academic.entity.GradeRecord;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

public final class AcademicCalculator {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final Comparator<GradeRecord> RECENCY = Comparator
            .comparing(GradeRecord::getSemester, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(GradeRecord::getUpdatedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(GradeRecord::getId, Comparator.nullsFirst(Comparator.naturalOrder()));

    private AcademicCalculator() {
    }

    public static AcademicCalculation calculate(List<GradeRecord> grades, List<CurriculumRequirement> requirements) {
        List<GradeRecord> effectiveConfirmed = effective(grades.stream()
                .filter(grade -> Boolean.TRUE.equals(grade.getConfirmed())).toList());
        List<GradeRecord> passed = effectiveConfirmed.stream()
                .filter(grade -> Boolean.TRUE.equals(grade.getPassed())).toList();
        List<GradeRecord> metrics = effectiveConfirmed.stream()
                .filter(grade -> Boolean.TRUE.equals(grade.getIncludedInGpa())).toList();

        Map<Long, CurriculumRequirement> requirementById = new HashMap<>();
        requirements.forEach(requirement -> requirementById.put(requirement.getId(), requirement));
        Map<Long, BigDecimal> earnedByRequirement = new HashMap<>();
        long unclassified = 0;
        for (GradeRecord grade : passed) {
            Long requirementId = grade.getRequirementId();
            if (requirementId == null || !requirementById.containsKey(requirementId)) {
                unclassified++;
                continue;
            }
            earnedByRequirement.merge(requirementId, credit(grade), BigDecimal::add);
        }

        List<RequirementProgress> progress = requirements.stream()
                .sorted(Comparator.comparing(CurriculumRequirement::getSortOrder,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(requirement -> {
                    BigDecimal earned = decimal(earnedByRequirement.getOrDefault(requirement.getId(), ZERO));
                    BigDecimal required = decimal(requirement.getRequiredCredits());
                    BigDecimal remaining = decimal(required.subtract(earned).max(ZERO));
                    BigDecimal percent = required.signum() == 0 ? ZERO : decimal(earned
                            .multiply(new BigDecimal("100")).divide(required, 2, RoundingMode.HALF_UP)
                            .min(new BigDecimal("100.00")));
                    return new RequirementProgress(requirement, earned, remaining, percent);
                }).toList();

        BigDecimal requiredCredits = decimal(progress.stream()
                .map(item -> item.requirement().getRequiredCredits()).filter(Objects::nonNull)
                .reduce(ZERO, BigDecimal::add));
        BigDecimal satisfiedCredits = decimal(progress.stream()
                .map(item -> item.earnedCredits().min(item.requirement().getRequiredCredits()))
                .reduce(ZERO, BigDecimal::add));
        BigDecimal earnedCredits = decimal(passed.stream().map(AcademicCalculator::credit)
                .reduce(ZERO, BigDecimal::add));

        return new AcademicCalculation(
                requiredCredits,
                earnedCredits,
                satisfiedCredits,
                decimal(requiredCredits.subtract(satisfiedCredits).max(ZERO)),
                weighted(metrics, GradeRecord::getScore),
                weighted(metrics, GradeRecord::getGradePoint),
                unclassified,
                progress,
                trends(passed, metrics));
    }

    public static String normalizeCourseCode(String value) {
        if (value == null || value.isBlank()) return null;
        return Normalizer.normalize(value, Normalizer.Form.NFKC).trim().toUpperCase(Locale.ROOT);
    }

    private static List<GradeRecord> effective(List<GradeRecord> records) {
        Map<String, GradeRecord> byCourse = new HashMap<>();
        for (GradeRecord grade : records) {
            byCourse.merge(courseKey(grade), grade,
                    (left, right) -> RECENCY.compare(left, right) >= 0 ? left : right);
        }
        return byCourse.values().stream()
                .sorted(Comparator.comparing(GradeRecord::getSemester,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
    }

    private static String courseKey(GradeRecord grade) {
        String code = normalizeCourseCode(grade.getCourseCode());
        if (code != null) return "CODE:" + code;
        String name = Normalizer.normalize(grade.getCourseName(), Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        return "NAME:" + name;
    }

    private static List<SemesterMetric> trends(List<GradeRecord> passed, List<GradeRecord> metrics) {
        Set<String> semesters = new TreeSet<>();
        passed.stream().map(GradeRecord::getSemester).filter(Objects::nonNull).forEach(semesters::add);
        metrics.stream().map(GradeRecord::getSemester).filter(Objects::nonNull).forEach(semesters::add);
        List<SemesterMetric> result = new ArrayList<>();
        for (String semester : semesters) {
            List<GradeRecord> semesterPassed = passed.stream()
                    .filter(grade -> semester.equals(grade.getSemester())).toList();
            List<GradeRecord> semesterMetrics = metrics.stream()
                    .filter(grade -> semester.equals(grade.getSemester())).toList();
            result.add(new SemesterMetric(
                    semester,
                    decimal(semesterPassed.stream().map(AcademicCalculator::credit).reduce(ZERO, BigDecimal::add)),
                    weighted(semesterMetrics, GradeRecord::getScore),
                    weighted(semesterMetrics, GradeRecord::getGradePoint)));
        }
        return result;
    }

    private static BigDecimal weighted(List<GradeRecord> records, Function<GradeRecord, BigDecimal> selector) {
        BigDecimal weightedValues = ZERO;
        BigDecimal credits = ZERO;
        for (GradeRecord grade : records) {
            BigDecimal value = selector.apply(grade);
            if (value == null) continue;
            BigDecimal credit = credit(grade);
            weightedValues = weightedValues.add(value.multiply(credit));
            credits = credits.add(credit);
        }
        if (credits.signum() == 0) return null;
        return decimal(weightedValues.divide(credits, 6, RoundingMode.HALF_UP));
    }

    private static BigDecimal credit(GradeRecord grade) {
        return grade.getCredit() == null ? ZERO : grade.getCredit();
    }

    private static BigDecimal decimal(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }
}
