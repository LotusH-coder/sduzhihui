package cn.edu.sdu.assistant.information.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 用户通知偏好：未建行时视为全部开启 */
@Data
@TableName("user_notification_pref")
public class UserNotificationPref {
    @TableId(type = IdType.INPUT) private Long userId;
    /** 新信息站内通知：1 开 0 关 */
    private Integer informationNew;
    private LocalDateTime updatedAt;
}
