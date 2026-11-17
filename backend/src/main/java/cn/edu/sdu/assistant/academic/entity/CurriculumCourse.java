package cn.edu.sdu.assistant.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("curriculum_course")
public class CurriculumCourse {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long planId;
    private Long requirementId;
    private String groupName;
    private String semester;
    private String courseCode;
    private String courseName;
    private BigDecimal credit;
}
