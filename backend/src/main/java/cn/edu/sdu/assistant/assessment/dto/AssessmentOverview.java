package cn.edu.sdu.assistant.assessment.dto;

import cn.edu.sdu.assistant.assessment.entity.AssessmentProfile;
import cn.edu.sdu.assistant.assessment.entity.AssessmentRecord;

import java.math.BigDecimal;
import java.util.List;

public record AssessmentOverview(
        String academicYear,
        AssessmentRuleView rules,
        AssessmentProfile profile,
        BigDecimal academicScore,
        AssessmentCalculation calculation,
        List<AssessmentRecord> records,
        String note
) {
}
