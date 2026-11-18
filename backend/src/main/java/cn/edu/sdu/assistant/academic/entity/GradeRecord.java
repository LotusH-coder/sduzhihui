package cn.edu.sdu.assistant.academic.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("grade_record")
public class GradeRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String courseCode;
    private String courseName;
    private String semester;
    private Long requirementId;
    private BigDecimal credit;
    private BigDecimal score;
    private BigDecimal gradePoint;
    private Boolean includedInGpa;
    private Boolean passed;
    private Boolean confirmed;
    private Long sourceAttachmentId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(fill = FieldFill.INSERT)
    private Long createdBy;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedBy;
}
