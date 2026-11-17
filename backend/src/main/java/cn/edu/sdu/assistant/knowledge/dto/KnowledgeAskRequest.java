package cn.edu.sdu.assistant.knowledge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record KnowledgeAskRequest(
        @NotBlank(message = "请输入问题") @Size(max = 200, message = "问题不能超过200个字符") String question
) {
}
