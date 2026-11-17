package cn.edu.sdu.assistant.information.service;

import cn.edu.sdu.assistant.information.dto.ExtractedInformation;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 可选的 AI 抽取器。未配置 AI_BASE_URL / AI_API_KEY 时直接返回空，由规则抽取兜底。
 * 只负责建议字段，不改变“需要人工确认”的约束。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiInformationExtractor {
    private final ObjectMapper json;

    @Value("${app.ai.base-url:}") private String baseUrl;
    @Value("${app.ai.api-key:}") private String apiKey;
    @Value("${app.ai.model:gpt-4o-mini}") private String model;

    public boolean configured() {
        return !baseUrl.isBlank() && !apiKey.isBlank();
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
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("temperature", 0);
            body.put("messages", new Object[]{
                    Map.of("role", "system", "content", "你只输出合法 JSON。"),
                    Map.of("role", "user", "content", prompt)
            });
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(trimEnd(baseUrl) + "/chat/completions"))
                    .timeout(Duration.ofSeconds(25))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                log.warn("AI 抽取失败，HTTP {}", response.statusCode());
                return Optional.empty();
            }
            String contentText = json.readTree(response.body())
                    .path("choices").path(0).path("message").path("content").asText("");
            JsonNode node = parseObject(contentText);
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

    private String trimEnd(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    public record AiResult(ExtractedInformation info, String rawJson) {
    }
}
