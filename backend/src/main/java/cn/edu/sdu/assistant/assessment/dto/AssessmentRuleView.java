package cn.edu.sdu.assistant.assessment.dto;

import cn.edu.sdu.assistant.assessment.service.AssessmentRuleCatalog.CategoryRule;

import java.math.BigDecimal;
import java.util.List;

public record AssessmentRuleView(
        String requestedAcademicYear,
        String ruleAcademicYear,
        String ruleVersion,
        String sourceDocument,
        boolean confirmed,
        String note,
        List<CategoryRule> categories,
        MoralRule moral,
        ComprehensiveRule comprehensive
) {
    public record MoralRule(
            BigDecimal baseScore,
            BigDecimal deductionMax,
            BigDecimal peerMax,
            BigDecimal teacherMax,
            String gradeNote
    ) {
    }

    public record ComprehensiveRule(
            BigDecimal academicWeight,
            BigDecimal abilityWeight,
            String note
    ) {
    }
}
