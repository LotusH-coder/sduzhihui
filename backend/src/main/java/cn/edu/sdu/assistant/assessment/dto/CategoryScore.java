package cn.edu.sdu.assistant.assessment.dto;

import java.math.BigDecimal;
import java.util.List;

public record CategoryScore(
        String code,
        String name,
        BigDecimal cap,
        BigDecimal baseCap,
        BigDecimal achievementCap,
        BigDecimal baseScore,
        BigDecimal achievementScore,
        BigDecimal score
) {
}
