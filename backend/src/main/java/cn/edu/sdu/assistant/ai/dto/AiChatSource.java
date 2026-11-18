package cn.edu.sdu.assistant.ai.dto;

/**
 * 问答来源。type 标示数据出处：KNOWLEDGE（知识库）、TODO（待办）、SCHEDULE（日程）、
 * INFORMATION（信息中心）、ACADEMIC（学业）。
 */
public record AiChatSource(
        String type,
        Long id,
        String title,
        String snippet,
        Long attachmentId,
        String originalName
) {
}
