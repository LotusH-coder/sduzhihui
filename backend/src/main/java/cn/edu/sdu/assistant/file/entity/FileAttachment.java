package cn.edu.sdu.assistant.file.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("file_attachment")
public class FileAttachment { @TableId(type=IdType.AUTO) private Long id; private Long userId; private String originalName; private String storedName; private String storageType; private String storagePath; /** 文件内容 SHA-256（小写十六进制），同用户去重用 */ private String contentHash; private String mimeType; private Long fileSize; private String businessType; private Long businessId; private LocalDateTime createdAt; @TableLogic private Integer deleted; }

