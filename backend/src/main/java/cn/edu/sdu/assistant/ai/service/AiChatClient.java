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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

/**
 * 统一的 AI 对话客户端，走 OpenAI 兼容的 /chat/completions 协议。
 * 默认对接 DeepSeek（https://api.deepseek.com + deepseek-chat），
 * 也可通过 AI_BASE_URL / AI_MODEL 切换到其他兼容服务。
 * 未配置 AI_API_KEY 时 configured() 为 false，调用方应回退到规则逻辑，不得伪造结果。
 *
 * 支持两种调用模式：
 *  1. 普通 chat() / chatJson() —— 一次性对话，返回模型文本；
 *  2. react() —— 带工具定义的多步工具调用，调用方传入一个执行器函数，
 *     收到 tool_calls 时会把所有调用交给执行器，把执行结果喂回模型，直到模型不再要求调用工具，
 *     最终返回模型的自然语言回答 + 中间调用记录。
 */
@Slf4j
@Component
public class AiChatClient {

    /** ReAct 步骤上限，防止工具链过长或陷入循环 */
    private static final int MAX_REACT_STEPS = 6;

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
     * ReAct 多步工具调用。
     *
     * @param tools      工具 schema 列表，每项形如：
     *                   { type: "function", function: { name, description, parameters: {...} } }
     * @param system     system prompt（ReAct 规则 + 角色）
     * @param user       初始 user 消息
     * @param maxTokens  每轮回复的 token 上限
     * @param executor   工具执行器：(toolName, arguments) -> 执行结果对象（任意 JSON 可序列化的结果均可，会被序列化为字符串喂回模型）
     * @return ReAct 执行结果：{ finalAnswer, traces:[{step, tool, args, result}] }
     */
    public ReactResult react(List<Map<String, Object>> tools, String system, String user,
                            int maxTokens, BiFunction<String, Map<String, Object>, Object> executor) {
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", system == null ? "" : system));
        messages.add(Map.of("role", "user", "content", user == null ? "" : user));

        List<ReactTrace> traces = new ArrayList<>();
        for (int step = 1; step <= MAX_REACT_STEPS; step++) {
            // 发带 tools 的请求
            JsonNode resp = callTools(messages, tools, maxTokens);
            if (resp == null) return ReactResult.failed("AI 调用失败", traces);

            JsonNode message = resp.path("choices").path(0).path("message");
            JsonNode toolCallsNode = message.path("tool_calls");

            // 模型不再要求调用工具 → 返回最终回答
            if (toolCallsNode.isMissingNode() || toolCallsNode.isNull() || !toolCallsNode.isArray() || toolCallsNode.isEmpty()) {
                String content = message.path("content").asText("").trim();
                return ReactResult.ok(content, traces);
            }

            // 有 tool_calls，逐个执行并把结果喂回
            String assistantContent = message.path("content").asText("");
            messages.add(buildAssistantWithCalls(message, assistantContent));

            for (JsonNode call : toolCallsNode) {
                String callId = call.path("id").asText("");
                String toolName = call.path("function").path("name").asText("");
                String argsStr = call.path("function").path("arguments").asText("{}");

                Map<String, Object> args = parseArgs(argsStr);
                Object result = executeSafely(executor, toolName, args);
                String resultText = serializeResult(result);

                traces.add(new ReactTrace(step, toolName, args, resultText));
                messages.add(Map.of("role", "tool", "tool_call_id", callId, "content", resultText));
            }
        }
        return ReactResult.failed("达到最大工具调用步数 " + MAX_REACT_STEPS + "，已停止", traces);
    }

    // ===== 内部实现 =====

    private JsonNode callTools(List<Map<String, Object>> messages, List<Map<String, Object>> tools, int maxTokens) {
        if (!configured()) return null;
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("temperature", 0);
            body.put("max_tokens", maxTokens);
            body.put("stream", false);
            body.put("messages", messages);
            if (tools != null && !tools.isEmpty()) body.put("tools", tools);
            body.put("tool_choice", "auto");

            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint()))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), java.nio.charset.StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                log.warn("ReAct AI 调用失败 {}：HTTP {} {}", provider(), response.statusCode(), brief(response.body()));
                return null;
            }
            return json.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("ReAct AI 调用被中断");
            return null;
        } catch (Exception e) {
            log.warn("ReAct AI 调用异常 {}：{}", provider(), e.getMessage());
            return null;
        }
    }

    /** 把含 tool_calls 的 assistant message 还原成可再次发送的 message 对象 */
    private Map<String, Object> buildAssistantWithCalls(JsonNode message, String content) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("role", "assistant");
        if (content != null && !content.isBlank()) out.put("content", content);
        List<Map<String, Object>> calls = new ArrayList<>();
        for (JsonNode call : message.path("tool_calls")) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("id", call.path("id").asText(""));
            c.put("type", call.path("type").asText("function"));
            Map<String, Object> fn = new LinkedHashMap<>();
            fn.put("name", call.path("function").path("name").asText(""));
            fn.put("arguments", call.path("function").path("arguments").asText("{}"));
            c.put("function", fn);
            calls.add(c);
        }
        out.put("tool_calls", calls);
        return out;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseArgs(String argsStr) {
        try {
            Object parsed = json.readValue(argsStr, Object.class);
            if (parsed instanceof Map) return (Map<String, Object>) parsed;
        } catch (Exception ignored) {}
        return new LinkedHashMap<>();
    }

    private Object executeSafely(BiFunction<String, Map<String, Object>, Object> executor,
                                 String toolName, Map<String, Object> args) {
        try {
            return executor.apply(toolName, args);
        } catch (Exception e) {
            return Map.of("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    private String serializeResult(Object result) {
        try {
            if (result == null) return "null";
            return json.writeValueAsString(result);
        } catch (Exception e) {
            return String.valueOf(result);
        }
    }

    /** 普通一次性对话 */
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

    // ===== 结果 DTO =====

    /** ReAct 完整执行结果，供调用方把中间 trace 一并返回给前端 */
    public record ReactResult(String finalAnswer, boolean success, String note, List<ReactTrace> traces) {
        public static ReactResult ok(String answer, List<ReactTrace> traces) {
            return new ReactResult(answer, true, null, traces);
        }
        public static ReactResult failed(String reason, List<ReactTrace> traces) {
            return new ReactResult("", false, reason, traces);
        }
    }

    /** 单个工具调用的 trace */
    public record ReactTrace(int step, String tool, Map<String, Object> args, String result) {}
}
