package cn.edu.sdu.assistant.ai.service;

import cn.edu.sdu.assistant.ai.dto.AiChatResult;
import cn.edu.sdu.assistant.ai.dto.AiChatSource;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeAskResult;
import cn.edu.sdu.assistant.knowledge.service.KnowledgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 助手问答：先检索本人知识库与相关业务数据，再把真实片段交给模型生成回答。
 * 检索命中时：模型只能依据给定片段作答，并用【编号】标注出处；
 * 检索未命中时：改用模型的通用知识正常回答，并明确提示“非来自个人资料”；
 * 模型未配置或调用失败时退回“只返回检索来源”，并明确提示用户自行核对。
 */
@Service
@RequiredArgsConstructor
public class AiChatService {
    private static final int MAX_QUESTION_LENGTH = 300;
    private static final int MAX_CONTEXT_ITEMS = 8;

    private static final String SYSTEM_PROMPT = """
            你是山东大学学生的个人学习助手。你只能依据用户消息中提供的「资料」回答。
            必须遵守：
            1. 不得使用资料以外的知识，不得编造事实、时间、数字或来源。
            2. 资料不足以回答时，直接说明“现有资料不足以回答”，并指出还缺少什么。
            3. 引用资料时用【编号】标注出处，编号必须与资料编号一致。
            4. 用中文回答，简洁分点，不输出 Markdown 标题。
            """;

    /** 未检索到个人资料时使用的通用问答提示词：允许模型用自身知识正常作答 */
    private static final String GENERAL_SYSTEM_PROMPT = """
            你是山东大学学生的个人学习助手。
            当前用户的知识库与个人数据中没有检索到与该问题相关的资料，请直接使用你自己的知识正常回答。
            必须遵守：
            1. 正常、完整地解答问题，不要以“资料不足”为由拒绝回答。
            2. 不要虚构来源、附件或用户个人数据，也不要声称答案来自用户的知识库。
            3. 用中文回答，简洁分点，不输出 Markdown 标题。
            """;

    private final KnowledgeService knowledgeService;
    private final AiQueryService queryService;
    private final AiChatClient ai;

    public AiChatResult chat(String question) {
        String q = question == null ? "" : question.trim();
        if (q.isBlank()) throw new BusinessException("请输入问题");
        if (q.length() > MAX_QUESTION_LENGTH) q = q.substring(0, MAX_QUESTION_LENGTH);

        List<AiChatSource> sources = new ArrayList<>();
        StringBuilder context = new StringBuilder();

        // 1) 知识库片段：与问题最相关的真实内容
        KnowledgeAskResult ask = knowledgeService.ask(q);
        for (var source : ask.sources()) {
            addSource(sources, context, "KNOWLEDGE", source.documentId(),
                    "知识库《" + safe(source.title()) + "》", safe(source.snippet()),
                    source.attachmentId(), source.originalName());
        }

        // 2) 按问题意图补充一类业务数据（待办/日程/信息/学业），作为带来源的上下文
        String tool = route(q);
        if (tool != null) {
            try {
                Map<String, Object> data = queryService.invoke(tool, "");
                Object rawItems = data.get("items");
                if (rawItems instanceof List<?> items) {
                    int added = 0;
                    for (Object raw : items) {
                        if (added >= 3) break;
                        if (!(raw instanceof Map<?, ?> item)) continue;
                        String primary = text(item.get("primary"));
                        String secondary = text(item.get("secondary"));
                        String tertiary = text(item.get("tertiary"));
                        String snippet = (secondary + " " + tertiary).trim();
                        addSource(sources, context, tool, asLong(item.get("id")),
                                toolLabel(tool) + "：" + primary, snippet, null, null);
                        added++;
                    }
                }
            } catch (RuntimeException ignored) {
                // 业务数据只是补充，失败不影响知识库问答
            }
        }

        String provider = ai.provider();
        String model = ai.model();
        if (sources.isEmpty()) {
            // 未命中本人知识库/业务数据：改用模型自身知识正常回答，不再直接拒答
            if (!ai.configured()) {
                return new AiChatResult(q, false, false, null,
                        "在你的知识库与个人数据中没有找到与该问题相关的内容，且 AI 模型尚未配置，暂时无法作答。可先上传课件或笔记后再试。",
                        List.of(), provider, model);
            }
            Optional<String> general = ai.chat(GENERAL_SYSTEM_PROMPT, q, 1200);
            if (general.isEmpty()) {
                return new AiChatResult(q, false, false, null,
                        "未在你的资料中找到相关内容，且 AI 调用失败，请稍后重试。",
                        List.of(), provider, model);
            }
            return new AiChatResult(q, true, true, general.get(),
                    "未在你的知识库中找到直接相关的资料，以下为模型的通用回答，请注意核对。",
                    List.of(), provider, model);
        }
        if (!ai.configured()) {
            return new AiChatResult(q, false, false, null,
                    "AI 模型尚未配置，已为你返回真实检索来源，请自行核对。",
                    sources, provider, model);
        }

        String userPrompt = context + "\n问题：" + q + "\n请依据以上资料回答，并在句末标注引用编号。";
        Optional<String> reply = ai.chat(SYSTEM_PROMPT, userPrompt, 1200);
        if (reply.isEmpty()) {
            return new AiChatResult(q, false, false, null,
                    "AI 调用失败，已返回检索来源，请稍后重试或直接查看来源片段。",
                    sources, provider, model);
        }
        return new AiChatResult(q, true, true, reply.get(),
                "回答基于你的知识库与个人数据生成，请以来源原文为准。", sources, provider, model);
    }

    /** 按问题关键词选择补充的数据源；知识库检索始终执行 */
    private String route(String question) {
        String q = question.toLowerCase();
        if (q.matches("(?s).*(待办|任务|作业|ddl|截止|要做).*")) return "TODO";
        if (q.matches("(?s).*(日程|会议|安排|课表|上课|时间表).*")) return "SCHEDULE";
        if (q.matches("(?s).*(成绩|学分|绩点|均分|选课|课程).*")) return "ACADEMIC";
        if (q.matches("(?s).*(通知|报名|讲座|活动|信息|申请).*")) return "INFORMATION";
        return null;
    }

    private String toolLabel(String tool) {
        return switch (tool) {
            case "TODO" -> "待办";
            case "SCHEDULE" -> "日程";
            case "INFORMATION" -> "信息";
            case "ACADEMIC" -> "学业";
            default -> "数据";
        };
    }

    private void addSource(List<AiChatSource> sources, StringBuilder context, String type, Long id,
                           String title, String snippet, Long attachmentId, String originalName) {
        if (sources.size() >= MAX_CONTEXT_ITEMS) return;
        int index = sources.size() + 1;
        sources.add(new AiChatSource(type, id, title, snippet, attachmentId, originalName));
        context.append("【").append(index).append("】").append(title).append('\n')
                .append(snippet == null || snippet.isBlank() ? "（无正文片段）" : snippet)
                .append("\n\n");
    }

    private Long asLong(Object value) {
        if (value instanceof Number number) return number.longValue();
        try {
            return value == null ? null : Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
