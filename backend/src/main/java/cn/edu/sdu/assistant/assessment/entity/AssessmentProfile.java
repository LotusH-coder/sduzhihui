package cn.edu.sdu.assistant.assessment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("assessment_profile")
public class AssessmentProfile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String academicYear;
    private Boolean physicalTestPassed;
    private BigDecimal moralDeduction;
    private BigDecimal moralPeerReview;
    private BigDecimal moralTeacherReview;
    private LocalDateTime updatedAt;
}
