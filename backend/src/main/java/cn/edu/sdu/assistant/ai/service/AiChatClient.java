package cn.edu.sdu.assistant.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 统一的 AI 对话客户端，走 OpenAI 兼容的 /chat/completions 协议。
 * 默认对接 DeepSeek（https://api.deepseek.com + deepseek-chat），
 * 也可通过 AI_BASE_URL / AI_MODEL 切换到其他兼容服务。
 * 未配置 AI_API_KEY 时 configured() 为 false，调用方应回退到规则逻辑，不得伪造结果。
 */
@Slf4j
@Component
public class AiChatClient {

    private final ObjectMapper json;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int timeoutSeconds;
    private final HttpClient http;

    public AiChatClient(ObjectMapper json,
                        @Value("${app.ai.base-url:https://api.deepseek.com}") String baseUrl,
                        @Value("${app.ai.api-key:}") String apiKey,
                        @Value("${app.ai.model:deepseek-chat}") String model,
                        @Value("${app.ai.timeout-seconds:30}") int timeoutSeconds) {
        this.json = json;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.timeoutSeconds = timeoutSeconds;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    /** 仅在配置了 API Key 时视为可用；baseUrl 与 model 已有默认值 */
    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String model() {
        return model;
    }

    /** 服务商标识，仅用于前端展示，不涉及密钥 */
    public String provider() {
        String url = baseUrl == null ? "" : baseUrl.toLowerCase();
        if (url.contains("deepseek")) return "DeepSeek";
        if (url.contains("openai")) return "OpenAI";
        return "OpenAI 兼容";
    }

    /** 普通对话，返回助手回复文本 */
    public Optional<String> chat(String system, String user, int maxTokens) {
        return complete(system, user, false, maxTokens);
    }

    /** JSON 模式对话：要求模型只输出 JSON 对象，用于结构化抽取 */
    public Optional<String> chatJson(String system, String user, int maxTokens) {
        return complete(system, user, true, maxTokens);
    }

    /**
     * 调用对话接口。任何异常都只记录日志并返回 empty，不影响主流程。
     * 日志中不打印请求头，避免泄露 API Key。
     */
    public Optional<String> complete(String system, String user, boolean jsonMode, int maxTokens) {
        if (!configured()) return Optional.empty();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("temperature", 0);
            body.put("max_tokens", maxTokens);
            body.put("stream", false);
            if (jsonMode) body.put("response_format", Map.of("type", "json_object"));
            body.put("messages", List.of(
                    Map.of("role", "system", "content", system == null ? "" : system),
                    Map.of("role", "user", "content", user == null ? "" : user)));
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint()))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), java.nio.charset.StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                log.warn("AI 调用失败 {}：HTTP {} {}", provider(), response.statusCode(), brief(response.body()));
                return Optional.empty();
            }
            JsonNode content = json.readTree(response.body())
                    .path("choices").path(0).path("message").path("content");
            String text = content.isMissingNode() || content.isNull() ? "" : content.asText("");
            return text.isBlank() ? Optional.empty() : Optional.of(text.trim());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("AI 调用被中断");
            return Optional.empty();
        } catch (Exception e) {
            log.warn("AI 调用异常 {}：{}", provider(), e.getMessage());
            return Optional.empty();
        }
    }

    /** 兼容 base-url 是否带 /v1 与结尾斜杠两种写法 */
    private String endpoint() {
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base + "/chat/completions";
    }

    private String brief(String body) {
        if (body == null) return "";
        String value = body.replaceAll("\\s+", " ").trim();
        return value.length() <= 200 ? value : value.substring(0, 200);
    }
}
