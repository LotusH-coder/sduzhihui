package cn.edu.sdu.assistant.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("curriculum_plan")
public class CurriculumPlan {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private Integer gradeYear;
    private String major;
    private String planVersion;
    private Long sourceAttachmentId;
    private String sourceDocument;
    private String scopeSourceDocument;
    private Boolean confirmed;
    private LocalDateTime createdAt;
}
