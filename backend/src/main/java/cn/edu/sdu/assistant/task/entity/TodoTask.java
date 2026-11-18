package cn.edu.sdu.assistant.task.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("todo_task") public class TodoTask { @TableId(type=IdType.AUTO) private Long id; private Long userId; private String title; private String description; private String priority; private String status; private LocalDateTime dueAt; private LocalDateTime remindAt; private LocalDateTime reminderSentAt; private String sourceType; private Long sourceId; private LocalDateTime createdAt; @TableField(fill=FieldFill.INSERT) private Long createdBy; @TableField(fill=FieldFill.INSERT_UPDATE) private Long updatedBy; @TableLogic private Integer deleted; }

