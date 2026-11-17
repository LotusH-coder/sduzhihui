package cn.edu.sdu.assistant.information.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 抽取结果。evidence 为规则抽取命中的原文片段证据（字段名 → 片段），
 * 用于在详情中让用户核对抽取字段是否来自原文；AI 覆盖时为 null。
 */
public record ExtractedInformation(
        String title, String publisher, String category,
        LocalDateTime activityStartAt, LocalDateTime activityEndAt, LocalDateTime deadlineAt,
        String location, String targetAudience, String materialRequirements, String summary,
        BigDecimal confidence, Map<String, String> evidence) {
}
