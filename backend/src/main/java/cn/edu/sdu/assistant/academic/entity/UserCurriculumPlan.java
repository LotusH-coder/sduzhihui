package cn.edu.sdu.assistant.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_curriculum_plan")
public class UserCurriculumPlan {
    @TableId(type = IdType.INPUT)
    private Long userId;
    private Long planId;
    private LocalDateTime selectedAt;
}
