package cn.edu.sdu.assistant.user.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("sys_user")
public class User {
    @TableId(type = IdType.AUTO) private Long id;
    private String studentNo; private String passwordHash; private String displayName;
    /** 角色：STUDENT 学生 / REVIEWER 学院审核 */
    private String role;
    private String email; private String status;
    private LocalDateTime createdAt;
    @TableLogic private Integer deleted;
}

