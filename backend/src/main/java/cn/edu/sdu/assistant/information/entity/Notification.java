package cn.edu.sdu.assistant.information.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("notification")
public class Notification {
    @TableId(type = IdType.AUTO) private Long id;
    private Long userId;
    private String type;
    private String title;
    private String body;
    private String businessType;
    private Long businessId;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;
}
