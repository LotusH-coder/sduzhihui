package cn.edu.sdu.assistant.common.audit.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 通用审核/状态变更留痕，按业务类型与业务 ID 关联。 */
@Data
@TableName("audit_record")
public class AuditRecord {
    @TableId(type = IdType.AUTO) private Long id;
    private String businessType;
    private Long businessId;
    private Long operatorId;
    private String fromStatus;
    private String toStatus;
    private String comment;
    private LocalDateTime createdAt;
}
