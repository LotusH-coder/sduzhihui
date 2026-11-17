package cn.edu.sdu.assistant.academic.dto;

import jakarta.validation.constraints.NotNull;

public record PlanSelectionRequest(
        @NotNull(message = "请选择培养方案") Long planId
) {
}
