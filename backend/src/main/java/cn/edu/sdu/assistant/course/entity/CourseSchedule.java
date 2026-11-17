package cn.edu.sdu.assistant.course.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDateTime; import java.time.LocalTime;
@Data @TableName("course_schedule") public class CourseSchedule { @TableId(type=IdType.AUTO) private Long id; private Long courseId; private Integer weekday; private Integer startSection; private Integer endSection; private LocalTime startTime; private LocalTime endTime; private String weeks; private String weekType; private String scheduleType; private String location; private LocalDateTime createdAt; @TableLogic private Integer deleted; }

