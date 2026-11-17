package cn.edu.sdu.assistant.assessment.dto;

import java.math.BigDecimal;

public record MoralScore(
        BigDecimal deduction,
        BigDecimal peerReview,
        BigDecimal teacherReview,
        BigDecimal score,
        String grade
) {
}
