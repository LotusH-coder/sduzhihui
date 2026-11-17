package cn.edu.sdu.assistant.experiment.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data;
@Data @TableName("experiment_dependency") public class ExperimentDependency { @TableId(type=IdType.AUTO) private Long id; private Long fromTaskId; private Long toTaskId; private String relationType; private String description; }

