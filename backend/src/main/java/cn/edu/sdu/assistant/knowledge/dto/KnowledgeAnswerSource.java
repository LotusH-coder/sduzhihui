package cn.edu.sdu.assistant.knowledge.dto;

/** 问答来源：一条真实命中的知识库文档片段，附附件下载引用。 */
public record KnowledgeAnswerSource(
        Long documentId,
        String title,
        String snippet,
        Long attachmentId,
        String originalName,
        String indexStatus
) {
}
