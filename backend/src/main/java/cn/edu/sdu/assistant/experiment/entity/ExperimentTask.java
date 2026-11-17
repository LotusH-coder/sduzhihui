package cn.edu.sdu.assistant.experiment.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("experiment_task") public class ExperimentTask { @TableId(type=IdType.AUTO) private Long id; private Long projectId; private Integer sequenceNo; private String name; private String objective; private String content; private String requirements; private String environment; private LocalDateTime publishedAt; private LocalDateTime officialDeadline; private Integer deadlineConfirmed; private LocalDateTime plannedAt; private LocalDateTime completedAt; private String status; private LocalDateTime createdAt; @TableLogic private Integer deleted; }

