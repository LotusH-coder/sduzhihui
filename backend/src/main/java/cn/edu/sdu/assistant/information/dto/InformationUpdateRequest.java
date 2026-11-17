package cn.edu.sdu.assistant.information.dto;

import java.time.LocalDateTime;

public record InformationUpdateRequest(
        String title, String category, String publisher, String location, String targetAudience,
        String materialRequirements, String summary, LocalDateTime activityStartAt, LocalDateTime activityEndAt,
        LocalDateTime deadlineAt, Integer deadlineConfirmed, String processStatus) {
}
