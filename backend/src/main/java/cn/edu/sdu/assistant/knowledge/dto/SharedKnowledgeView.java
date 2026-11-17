package cn.edu.sdu.assistant.knowledge.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 凭分享码可见的资料摘要（免登录只读）：标题、摘要、关键词与要点片段，不含全文与附件 */
public record SharedKnowledgeView(String title, String docType, String summary, List<String> keywords,
                                  String snippet, String ownerName, LocalDateTime createdAt) {
}
