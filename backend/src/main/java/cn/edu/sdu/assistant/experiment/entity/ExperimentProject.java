package cn.edu.sdu.assistant.experiment.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("experiment_project") public class ExperimentProject { @TableId(type=IdType.AUTO) private Long id; private Long userId; private Long courseId; private String name; private String description; private LocalDateTime createdAt; @TableLogic private Integer deleted; }

