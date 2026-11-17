package cn.edu.sdu.assistant.information.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("campus_information")
public class CampusInformation {
    @TableId(type = IdType.AUTO) private Long id;
    private Long userId;
    private Long sourceId;
    private String title;
    private String category;
    private String originalContent;
    private String originalUrl;
    private Long attachmentId;
    private String fingerprint;
    private String publisher;
    private String location;
    private String targetAudience;
    private LocalDateTime activityStartAt;
    private LocalDateTime activityEndAt;
    private LocalDateTime deadlineAt;
    private Integer deadlineConfirmed;
    private String summary;
    private String materialRequirements;
    private BigDecimal aiConfidence;
    private String aiRawJson;
    private String processStatus;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic private Integer deleted;
}
