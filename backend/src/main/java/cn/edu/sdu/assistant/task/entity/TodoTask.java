package cn.edu.sdu.assistant.task.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("todo_task") public class TodoTask { @TableId(type=IdType.AUTO) private Long id; private Long userId; private String title; private String description; private String priority; private String status; private LocalDateTime dueAt; private String sourceType; private Long sourceId; private LocalDateTime createdAt; @TableLogic private Integer deleted; }

