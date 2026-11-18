package cn.edu.sdu.assistant.college.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 新增学院：编码用于导入名单匹配，创建后不可修改 */
public record CollegeRequest(
        @NotBlank(message = "请填写学院编码")
        @Pattern(regexp = "^[A-Za-z0-9_-]{2,32}$", message = "学院编码仅支持字母、数字、下划线和中划线")
        String collegeCode,
        @NotBlank(message = "请填写学院名称")
        @Size(max = 128, message = "学院名称不能超过128个字符")
        String collegeName,
        Boolean enabled,
        Integer sortOrder
) {
}
