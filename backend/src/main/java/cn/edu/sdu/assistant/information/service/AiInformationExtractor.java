package cn.edu.sdu.assistant.information.service;

import cn.edu.sdu.assistant.ai.service.AiChatClient;
import cn.edu.sdu.assistant.information.dto.ExtractedInformation;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 可选的 AI 抽取器。未配置 AI_API_KEY 时直接返回空，由规则抽取兜底。
 * 只负责建议字段，不改变“需要人工确认”的约束。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiInformationExtractor {
    private final ObjectMapper json;
    private final AiChatClient ai;

    public boolean configured() {
        return ai.configured();
    }

    public Optional<AiResult> extract(String title, String content) {
        if (!configured() || content == null || content.isBlank()) return Optional.empty();
        try {
            String prompt = """
                    你是校园通知信息抽取助手。只输出 JSON 对象，不要输出解释或 Markdown。
                    字段：title, category, activityStartAt, activityEndAt, deadlineAt, location,
                    targetAudience, materialRequirements, summary, confidence。
                    category 只能取 NOTICE/LECTURE/COMPETITION/RECRUIT/VOLUNTEER/SCHOLARSHIP/TRAINING/MEETING/ACADEMIC。
                    时间格式 yyyy-MM-ddTHH:mm:ss，无法确定就填 null。confidence 为 0 到 1 的小数。
                    标题：%s
                    正文：
                    %s
                    """.formatted(title == null ? "" : title, limit(content, 6000));
            Optional<String> contentText = ai.chatJson("你只输出合法 JSON。", prompt, 1200);
            if (contentText.isEmpty()) return Optional.empty();
            JsonNode node = parseObject(contentText.get());
            if (node == null || node.isEmpty()) return Optional.empty();
            ExtractedInformation info = new ExtractedInformation(
                    text(node, "title"), null, text(node, "category"),
                    date(node, "activityStartAt"), date(node, "activityEndAt"), date(node, "deadlineAt"),
                    text(node, "location"), text(node, "targetAudience"), text(node, "materialRequirements"),
                    text(node, "summary"), node.path("confidence").isNumber()
                    ? node.path("confidence").decimalValue() : new BigDecimal("0.65"),
                    null);
            return Optional.of(new AiResult(info, node.toString()));
        } catch (Exception e) {
            log.warn("AI 抽取调用失败：{}", e.getMessage());
            return Optional.empty();
        }
    }

    private JsonNode parseObject(String content) {
        try {
            int start = content.indexOf('{');
            int end = content.lastIndexOf('}');
            if (start < 0 || end <= start) return null;
            return json.readTree(content.substring(start, end + 1));
        } catch (Exception e) {
            return null;
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText(null);
    }

    private LocalDateTime date(JsonNode node, String field) {
        String value = text(node, field);
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim().replace(' ', 'T').replace("/", "-");
        try {
            if (normalized.length() == 10) return LocalDateTime.parse(normalized + "T00:00:00");
            return LocalDateTime.parse(normalized.length() > 19 ? normalized.substring(0, 19) : normalized);
        } catch (Exception e) {
            return null;
        }
    }

    private String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    /**
     * 自动为一条信息生成 2-5 个标签。
     * 规则：先用关键词匹配快速打基础标签；配置了 AI 时再让 AI 补充/修正。
     * 返回的标签名都 trim 过，已过滤空串和重复。
     */
    public List<String> extractTags(String title, String content, String category) {
        List<String> tags = new ArrayList<>();
        String text = (title == null ? "" : title) + " " + (content == null ? "" : content);
        String lower = text.toLowerCase(Locale.ROOT);
        // 1) category 兜底标签
        if (category != null && !category.isBlank()) tags.add(normalizeCategoryToTag(category));
        // 2) 关键词匹配打标签（快，0 token 消耗）
        if (lower.contains("招聘") || lower.contains("诚聘") || lower.contains("岗位")) tags.add("招聘");
        if (lower.contains("讲座") || lower.contains("报告") || lower.contains("论坛")) tags.add("讲座");
        if (lower.contains("比赛") || lower.contains("大赛") || lower.contains("竞赛") || lower.contains("程序设计")) tags.add("竞赛");
        if (lower.contains("报名") || lower.contains("申请") || lower.contains("填报")) tags.add("报名");
        if (lower.contains("奖学金") || lower.contains("助学金") || lower.contains("资助")) tags.add("奖学金");
        if (lower.contains("截止") || lower.contains("ddl") || lower.contains("deadline")) tags.add("截止日期");
        if (lower.contains("实习") || lower.contains("暑期实践")) tags.add("实习");
        if (lower.contains("考试") || lower.contains("期末") || lower.contains("补考")) tags.add("考试");
        if (lower.contains("培训") || lower.contains("训练营") || lower.contains("课程")) tags.add("培训");
        if (lower.contains("会议") || lower.contains("党委") || lower.contains("支部")) tags.add("会议");
        if (lower.contains("招生") || lower.contains("专业") || lower.contains("微专业")) tags.add("招生");
        // 3) AI 补充（若可用）：让 AI 基于全文挑 2-3 个领域标签
        if (configured() && (title != null || content != null)) {
            try {
                String prompt = """
                        你是校园信息标签助手。只输出 JSON 数组，不要解释。
                        从候选标签里挑 2-4 个最贴合的，或自己创建合理标签（中文，2-6 字）。
                        候选：招聘、讲座、竞赛、报名、奖学金、截止日期、实习、考试、培训、会议、招生、活动、重要、通知。
                        只返回 ["标签1","标签2"] 这样的 JSON 数组。
                        标题：%s
                        正文（前 800 字）：%s
                        """.formatted(title == null ? "" : title, limit(content == null ? "" : content, 800));
                Optional<String> reply = ai.chatJson("你只输出合法 JSON 数组。", prompt, 400);
                if (reply.isPresent()) {
                    List<String> aiTags = parseStringArray(reply.get());
                    for (String t : aiTags) {
                        String trimmed = t == null ? "" : t.trim();
                        if (!trimmed.isBlank() && trimmed.length() <= 10 && !tags.contains(trimmed)) {
                            tags.add(trimmed);
                        }
                        if (tags.size() >= 5) break;
                    }
                }
            } catch (Exception e) {
                log.debug("AI 标签补充跳过：{}", e.getMessage());
            }
        }
        // 去重 + 截断
        List<String> dedup = new ArrayList<>();
        for (String t : tags) {
            String trimmed = t.trim();
            if (!trimmed.isBlank() && !dedup.contains(trimmed)) dedup.add(trimmed);
            if (dedup.size() >= 5) break;
        }
        return dedup;
    }

    /** category 枚举 → 友好标签名。未命中则原样返回。 */
    private String normalizeCategoryToTag(String category) {
        return switch (category.toUpperCase(Locale.ROOT)) {
            case "RECRUIT" -> "招聘";
            case "LECTURE" -> "讲座";
            case "COMPETITION" -> "竞赛";
            case "SCHOLARSHIP" -> "奖学金";
            case "TRAINING" -> "培训";
            case "MEETING" -> "会议";
            case "VOLUNTEER" -> "志愿";
            case "ACADEMIC" -> "学术";
            case "NOTICE" -> "通知";
            default -> category;
        };
    }

    private List<String> parseStringArray(String content) {
        try {
            int start = content.indexOf('[');
            int end = content.lastIndexOf(']');
            if (start < 0 || end <= start) return List.of();
            JsonNode node = json.readTree(content.substring(start, end + 1));
            if (!node.isArray()) return List.of();
            List<String> out = new ArrayList<>();
            for (JsonNode n : node) out.add(n.asText());
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    public record AiResult(ExtractedInformation info, String rawJson) {
    }
}
