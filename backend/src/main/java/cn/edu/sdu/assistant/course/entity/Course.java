package cn.edu.sdu.assistant.course.entity;
import com.baomidou.mybatisplus.annotation.*; import lombok.Data; import java.math.BigDecimal; import java.time.LocalDateTime;
@Data @TableName("course") public class Course { @TableId(type=IdType.AUTO) private Long id; private Long userId; private String courseCode; private String courseName; private String teacher; private String semester; private BigDecimal credit; private LocalDateTime createdAt; @TableLogic private Integer deleted; }

