package cn.edu.sdu.assistant.importer.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("data_import_candidate") public class DataImportCandidate { @TableId(type=IdType.AUTO) private Long id; private Long batchId; private Long userId; private Integer rowNo; private String sourceSheet; private String candidateType; private String rawJson; private String parsedJson; private String status; private LocalDateTime createdAt; }

