package cn.edu.sdu.assistant.knowledge.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** Mapper 搜索查询的扁平结果行；keywords/contentText 由服务层解析加工，不直接返回前端。 */
@Data
public class KnowledgeSearchRow {
    private Long id;
    private Long attachmentId;
    private String docType;
    private String title;
    private Long courseId;
    private String semester;
    private String projectName;
    private String keywords;
    private String summary;
    private String contentText;
    private String indexStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Double relevance;
}
