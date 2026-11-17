package cn.edu.sdu.assistant.knowledge.dto;

import java.util.List;

/**
 * 检索式问答结果。只做来源追溯：返回知识库中真实命中的片段，不做 AI 生成；
 * 未命中时 answered=false 并如实提示，绝不编造答案。
 */
public record KnowledgeAskResult(
        String question,
        boolean answered,
        String message,
        List<KnowledgeAnswerSource> sources
) {
}
