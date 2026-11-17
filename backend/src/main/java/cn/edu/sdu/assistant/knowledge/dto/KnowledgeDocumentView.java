package cn.edu.sdu.assistant.knowledge.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 知识库文档视图。preview 仅详情接口返回（截断正文），snippet 仅搜索命中时返回。 */
public record KnowledgeDocumentView(
        Long id,
        String docType,
        String title,
        Long attachmentId,
        String originalName,
        Long courseId,
        String courseName,
        String semester,
        String projectName,
        List<String> keywords,
        String summary,
        String snippet,
        String indexStatus,
        String statusMessage,
        String preview,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
