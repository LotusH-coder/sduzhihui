package cn.edu.sdu.assistant.information.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ExtractedInformation(
        String title, String publisher, String category,
        LocalDateTime activityStartAt, LocalDateTime activityEndAt, LocalDateTime deadlineAt,
        String location, String targetAudience, String materialRequirements, String summary,
        BigDecimal confidence) {
}
