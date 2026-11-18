package cn.edu.sdu.assistant.ai.dto;

import java.util.List;

/**
 * 助手问答结果。
 * generated=true 表示回答由模型基于检索片段生成；false 表示未启用模型或调用失败，
 * 此时只返回真实检索来源，绝不伪造答案。
 */
public record AiChatResult(
        String question,
        boolean answered,
        boolean generated,
        String answer,
        String message,
        List<AiChatSource> sources,
        String provider,
        String model
) {
}
