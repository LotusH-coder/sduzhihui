package cn.edu.sdu.assistant.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("curriculum_requirement")
public class CurriculumRequirement {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long planId;
    private String categoryCode;
    private String categoryName;
    private String groupName;
    private String courseAttribute;
    private BigDecimal requiredCredits;
    private Integer sortOrder;
}
