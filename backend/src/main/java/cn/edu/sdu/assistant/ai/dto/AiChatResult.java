package cn.edu.sdu.assistant.ai.dto;

import java.util.List;
import java.util.Map;

/**
 * 助手问答结果。
 * generated=true 表示回答由模型基于检索片段生成；false 表示未启用模型或调用失败，
 * 此时只返回真实检索来源，绝不伪造答案。
 *
 * ReAct 模式下 traces 会填充每步工具调用记录（工具名、参数、返回值），供前端展示中间过程；
 * 非 ReAct 模式下 traces 为 null，sources 正常返回。
 */
public class AiChatResult {
    private String question;
    private boolean answered;
    private boolean generated;
    private String answer;
    private String message;
    private List<AiChatSource> sources;
    private String provider;
    private String model;
    /** ReAct 工具调用 trace，非 ReAct 为 null */
    private List<Map<String, Object>> traces;

    public AiChatResult(String question, boolean answered, boolean generated, String answer,
                        String message, List<AiChatSource> sources, String provider, String model) {
        this.question = question;
        this.answered = answered;
        this.generated = generated;
        this.answer = answer;
        this.message = message;
        this.sources = sources;
        this.provider = provider;
        this.model = model;
    }

    public AiChatResult(String question, boolean answered, boolean generated, String answer,
                        String message, List<AiChatSource> sources, String provider, String model,
                        List<Map<String, Object>> traces) {
        this(question, answered, generated, answer, message, sources, provider, model);
        this.traces = traces;
    }

    // getters / setters
    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }
    public boolean isAnswered() { return answered; }
    public void setAnswered(boolean answered) { this.answered = answered; }
    public boolean isGenerated() { return generated; }
    public void setGenerated(boolean generated) { this.generated = generated; }
    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public List<AiChatSource> getSources() { return sources; }
    public void setSources(List<AiChatSource> sources) { this.sources = sources; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public List<Map<String, Object>> getTraces() { return traces; }
    public void setTraces(List<Map<String, Object>> traces) { this.traces = traces; }
}
