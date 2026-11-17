package cn.edu.sdu.assistant.assessment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("assessment_rule_set")
public class AssessmentRuleSet {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String academicYear;
    private String ruleVersion;
    private String sourceDocument;
    private Boolean confirmed;
    private String note;
    private LocalDateTime createdAt;
}
