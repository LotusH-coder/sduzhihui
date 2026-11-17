package cn.edu.sdu.assistant.calendar.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime;
@Data @TableName("calendar_event") public class CalendarEvent { @TableId(type=IdType.AUTO) private Long id; private Long userId; private String title; private String eventType; private LocalDateTime startAt; private LocalDateTime endAt; private String location; private String sourceType; private Long sourceId; private Integer confirmed; private LocalDateTime createdAt; @TableLogic private Integer deleted; }

