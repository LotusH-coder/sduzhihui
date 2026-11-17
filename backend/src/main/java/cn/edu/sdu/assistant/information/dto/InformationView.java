package cn.edu.sdu.assistant.information.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record InformationView(
        Long id, String title, String category, String publisher, String originalUrl,
        LocalDateTime activityStartAt, LocalDateTime activityEndAt, LocalDateTime deadlineAt,
        Integer deadlineConfirmed, String location, String targetAudience, String materialRequirements,
        String summary, String originalContent, String processStatus, LocalDateTime readAt,
        LocalDateTime createdAt, List<String> tags, BigDecimal aiConfidence, String sourceName,
        Long attachmentId, boolean unread, Map<String, String> evidence) {
}
