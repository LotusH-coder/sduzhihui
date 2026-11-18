package cn.edu.sdu.assistant.assessment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 综测审核任务分配留痕：分配与转交均记录来源、目标与操作人 */
@Data
@TableName("assessment_assignment_log")
public class AssessmentAssignmentLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long recordId;
    /** ASSIGN 批量分配 / TRANSFER 转交 */
    private String action;
    private Long fromUserId;
    private Long toUserId;
    private Long operatorId;
    private String remark;
    private LocalDateTime createdAt;
}
