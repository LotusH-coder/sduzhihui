package cn.edu.sdu.assistant.college.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 审核员与负责学院的多对多关系 */
@Data
@TableName("sys_user_college")
public class UserCollege {
    private Long userId;
    private Long collegeId;
    private LocalDateTime createdAt;
}
