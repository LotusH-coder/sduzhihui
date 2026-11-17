package cn.edu.sdu.assistant.knowledge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 知识库资料分享：一条文档同一时间至多一个有效分享码，撤销后可重新生成 */
@Data
@TableName("knowledge_share")
public class KnowledgeShare {
    @TableId(type = IdType.AUTO) private Long id;
    private Long docId;
    private Long ownerId;
    private String shareCode;
    private LocalDateTime revokedAt;
    private LocalDateTime createdAt;
}
