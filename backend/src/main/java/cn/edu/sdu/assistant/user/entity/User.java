package cn.edu.sdu.assistant.user.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("sys_user")
public class User {
    @TableId(type = IdType.AUTO) private Long id;
    private String studentNo; private String passwordHash; private String displayName;
    /** 角色：STUDENT 学生 / REVIEWER 学院审核 / ADMIN 管理员 */
    private String role;
    /** 学生所属学院 id，未归属时为空 */
    private Long collegeId;
    private String email; private String status;
    private LocalDateTime createdAt;
    @TableLogic private Integer deleted;
}

