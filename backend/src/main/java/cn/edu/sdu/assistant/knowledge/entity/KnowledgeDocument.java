package cn.edu.sdu.assistant.knowledge.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库文档。表结构来自 V1 基线，V6 增量扩展 doc_type / content_text / updated_at。
 * index_status: INDEXED=正文已建全文索引，FAILED=正文提取失败（如扫描件），ARCHIVED_ONLY=仅存档不支持全文检索。
 */
@Data
@TableName("knowledge_document")
public class KnowledgeDocument {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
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
    @TableField(fill = FieldFill.INSERT)
    private Long createdBy;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedBy;
    @TableLogic
    private Integer deleted;
}
