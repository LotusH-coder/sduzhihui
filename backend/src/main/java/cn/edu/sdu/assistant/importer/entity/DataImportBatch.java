package cn.edu.sdu.assistant.importer.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("data_import_batch") public class DataImportBatch { @TableId(type=IdType.AUTO) private Long id; private Long userId; private Long attachmentId; private String importType; private String detectedType; private String fileName; private String status; private Integer totalRows; private Integer validRows; private String errorMessage; private LocalDateTime createdAt; }

