package cn.edu.sdu.assistant.knowledge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 文本笔记创建请求。 */
public record KnowledgeNoteRequest(
        @Size(max = 255, message = "标题不能超过255个字符") String title,
        @NotBlank(message = "请输入笔记内容") String content,
        Long courseId,
        @Size(max = 40, message = "学期不能超过40个字符") String semester,
        @Size(max = 128, message = "项目名不能超过128个字符") String projectName,
        @Size(max = 500, message = "关键词不能超过500个字符") String keywords,
        @Size(max = 1000, message = "摘要不能超过1000个字符") String summary
) {
}
