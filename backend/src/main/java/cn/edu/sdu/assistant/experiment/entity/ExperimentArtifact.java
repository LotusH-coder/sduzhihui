package cn.edu.sdu.assistant.experiment.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("experiment_artifact") public class ExperimentArtifact { @TableId(type=IdType.AUTO) private Long id; private Long taskId; private Long attachmentId; private String artifactType; private String description; private LocalDateTime createdAt; }

