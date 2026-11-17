package cn.edu.sdu.assistant.information.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("information_source")
public class InformationSource {
    @TableId(type = IdType.AUTO) private Long id;
    private Long userId;
    private String name;
    private String sourceType;
    private String sourceUrl;
    private String encoding;
    private Integer enabled;
    private Integer fetchIntervalMinutes;
    private LocalDateTime lastFetchedAt;
    private String lastStatus;
    private String lastError;
    /** 下次允许抓取的时间；调度器只抓取已到期来源，手动抓取也据此限流 */
    private LocalDateTime nextFetchAt;
    /** 连续失败次数，用于失败退避重试 */
    private Integer consecutiveFailures;
    private LocalDateTime createdAt;
}
