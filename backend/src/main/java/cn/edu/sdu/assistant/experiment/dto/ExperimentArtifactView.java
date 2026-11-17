package cn.edu.sdu.assistant.experiment.dto;
import java.time.LocalDateTime;
/** 实验成果视图：附带附件原始名称与类型，便于前端预览和下载。 */
public record ExperimentArtifactView(Long id, Long taskId, Long attachmentId, String artifactType, String description, String originalName, Long fileSize, String mimeType, LocalDateTime createdAt) {}
