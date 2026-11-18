package cn.edu.sdu.assistant.assessment.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("assessment_record")
public class AssessmentRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String academicYear;
    private String categoryCode;
    private String sectionCode;
    private String itemCode;
    private String levelCode;
    private Boolean lecture;
    private String roleCode;
    private String awardCode;
    private Integer teamIndex;
    private BigDecimal quantity;
    private String groupKey;
    private BigDecimal score;
    private BigDecimal reviewScore;
    private String status;
    private String reviewer;
    /** 审核任务处理人：仅作分工标记，不锁定审核权限 */
    private Long assigneeId;
    private LocalDateTime assignedAt;
    private String reviewComment;
    private LocalDateTime submittedAt;
    private LocalDateTime reviewedAt;
    private Long evidenceAttachmentId;
    private String note;
    @TableLogic
    private Integer deleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(fill = FieldFill.INSERT)
    private Long createdBy;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedBy;
}
