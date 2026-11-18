package cn.edu.sdu.assistant.college.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 修改学院：编码不可改，仅维护名称、启用状态与排序 */
public record CollegeUpdateRequest(
        @NotBlank(message = "请填写学院名称")
        @Size(max = 128, message = "学院名称不能超过128个字符")
        String collegeName,
        @NotNull(message = "请选择是否启用")
        Boolean enabled,
        Integer sortOrder
) {
}
