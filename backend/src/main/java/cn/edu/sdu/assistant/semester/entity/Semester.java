package cn.edu.sdu.assistant.semester.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.time.LocalDate; import java.time.LocalDateTime;
@Data @TableName("semester") public class Semester { @TableId(type=IdType.AUTO) private Long id; private String academicYear; private Integer term; private String name; private LocalDate startDate; private Integer totalWeeks; private Integer currentFlag; private LocalDateTime createdAt; }
