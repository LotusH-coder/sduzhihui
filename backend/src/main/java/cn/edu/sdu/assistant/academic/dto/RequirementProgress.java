package cn.edu.sdu.assistant.academic.dto;

import cn.edu.sdu.assistant.academic.entity.CurriculumRequirement;

import java.math.BigDecimal;

public record RequirementProgress(
        CurriculumRequirement requirement,
        BigDecimal earnedCredits,
        BigDecimal remainingCredits,
        BigDecimal progressPercent
) {
}
