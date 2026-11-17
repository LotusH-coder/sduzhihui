package cn.edu.sdu.assistant.ai.service;

import cn.edu.sdu.assistant.academic.service.AcademicService;
import cn.edu.sdu.assistant.calendar.entity.CalendarEvent;
import cn.edu.sdu.assistant.calendar.mapper.CalendarEventMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.information.entity.CampusInformation;
import cn.edu.sdu.assistant.information.mapper.CampusInformationMapper;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeAskResult;
import cn.edu.sdu.assistant.knowledge.service.KnowledgeService;
import cn.edu.sdu.assistant.task.entity.TodoTask;
import cn.edu.sdu.assistant.task.mapper.TodoTaskMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AI 助手只读查询工具集。
 * 所有结果都是对本人数据的实时检索，不做任何模型生成、不编造内容；
 * 每个工具返回统一行结构（id/primary/secondary/tertiary）并标注数据来源，便于用户核对。
 */
@Service
@RequiredArgsConstructor
public class AiQueryService {
    private static final int RESULT_LIMIT = 10;

    private final TodoTaskMapper todos;
    private final CalendarEventMapper events;
    private final CampusInformationMapper information;
    private final AcademicService academicService;
    private final KnowledgeService knowledgeService;

    /** 工具清单：供助手页展示与后续模型做工具注册 */
    public List<Map<String, Object>> tools() {
        List<Map<String, Object>> tools = new ArrayList<>();
        tools.add(tool("TODO", "待办查询", "查询我的待办任务（可按标题关键词过滤）", "待办中心 todo_task（本人数据）"));
        tools.add(tool("SCHEDULE", "日程查询", "查询未来日程与提醒（可按标题关键词过滤）", "日历中心 calendar_event（本人数据）"));
        tools.add(tool("INFORMATION", "信息待处理", "查询信息收件箱中待确认与 7 天内截止的条目", "信息中心 campus_information（本人数据）"));
        tools.add(tool("ACADEMIC", "学业概览", "查询学分修读进度、加权平均分与可按课程名过滤的成绩", "学业中心培养方案与成绩单（本人数据）"));
        tools.add(tool("KNOWLEDGE", "知识库检索", "按关键词检索我的知识库文档片段", "知识库 knowledge_document（本人数据）"));
        return tools;
    }

    /** 执行只读查询；鉴权由拦截器保证，此处再校验当前用户上下文 */
    public Map<String, Object> invoke(String code, String keyword) {
        Long userId = UserContext.requireUserId();
        String toolCode = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        String kw = keyword == null ? "" : keyword.trim();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tool", toolCode);
        out.put("keyword", kw);
        boolean filtered = !kw.isEmpty();
        switch (toolCode) {
            case "TODO" -> {
                List<TodoTask> rows = todos.selectList(Wrappers.<TodoTask>lambdaQuery()
                        .eq(TodoTask::getUserId, userId)
                        .like(filtered, TodoTask::getTitle, kw)
                        .orderByAsc(TodoTask::getDueAt)
                        .last("LIMIT " + RESULT_LIMIT));
                List<Map<String, Object>> items = rows.stream()
                        .map(t -> row(t.getId(), t.getTitle(), t.getDueAt() == null ? "无截止时间" : t.getDueAt().toString().replace('T', ' '),
                                t.getStatus() == null ? "" : t.getStatus()))
                        .toList();
                out.put("source", "待办中心（实时查询，非 AI 生成）");
                out.put("items", items);
                out.put("count", items.size());
            }
            case "SCHEDULE" -> {
                List<CalendarEvent> rows = events.selectList(Wrappers.<CalendarEvent>lambdaQuery()
                        .eq(CalendarEvent::getUserId, userId)
                        .ge(CalendarEvent::getStartAt, LocalDateTime.now())
                        .like(filtered, CalendarEvent::getTitle, kw)
                        .orderByAsc(CalendarEvent::getStartAt)
                        .last("LIMIT " + RESULT_LIMIT));
                List<Map<String, Object>> items = rows.stream()
                        .map(e -> row(e.getId(), e.getTitle(), e.getStartAt() == null ? "" : e.getStartAt().toString().replace('T', ' '),
                                e.getLocation() == null ? "" : e.getLocation()))
                        .toList();
                out.put("source", "日历中心（实时查询，非 AI 生成）");
                out.put("items", items);
                out.put("count", items.size());
            }
            case "INFORMATION" -> {
                List<CampusInformation> rows = information.selectList(Wrappers.<CampusInformation>lambdaQuery()
                        .eq(CampusInformation::getUserId, userId)
                        .eq(CampusInformation::getProcessStatus, "PENDING")
                        .like(filtered, CampusInformation::getTitle, kw)
                        .orderByAsc(CampusInformation::getDeadlineAt)
                        .last("LIMIT " + RESULT_LIMIT));
                List<Map<String, Object>> items = rows.stream()
                        .map(i -> row(i.getId(), i.getTitle(),
                                i.getDeadlineAt() == null ? "未识别截止时间" : "截止 " + i.getDeadlineAt().toString().replace('T', ' '),
                                i.getCategory() == null ? "" : i.getCategory()))
                        .toList();
                out.put("source", "信息中心待确认条目（实时查询，非 AI 生成）");
                out.put("items", items);
                out.put("count", items.size());
            }
            case "ACADEMIC" -> {
                List<Map<String, Object>> items = new ArrayList<>();
                var overview = academicService.overview();
                items.add(row(0L, "已获学分 " + overview.earnedCredits() + " / 要求 " + overview.requiredCredits(),
                        "加权平均分 " + overview.weightedScore(), "加权绩点 " + overview.weightedGradePoint()));
                if (filtered) {
                    academicService.grades().stream()
                            .filter(g -> g.getCourseName() != null && g.getCourseName().contains(kw))
                            .limit(RESULT_LIMIT)
                            .forEach(g -> items.add(row(g.getId(), g.getCourseName(),
                                    g.getSemester() == null ? "" : g.getSemester(),
                                    "分数 " + g.getScore() + " · 绩点 " + g.getGradePoint())));
                }
                out.put("source", "学业中心培养方案与成绩单（实时查询，非 AI 生成）");
                out.put("items", items);
                out.put("count", items.size());
            }
            case "KNOWLEDGE" -> {
                if (!filtered) throw new BusinessException("知识库检索需要输入关键词");
                KnowledgeAskResult result = knowledgeService.ask(kw);
                List<Map<String, Object>> items = result.sources().stream()
                        .limit(RESULT_LIMIT)
                        .map(s -> row(s.documentId(), s.title() == null ? "" : s.title(), s.snippet(),
                                s.originalName() == null ? "" : s.originalName()))
                        .toList();
                out.put("source", "知识库检索（实时查询，非 AI 生成）");
                out.put("items", items);
                out.put("count", items.size());
                out.put("answered", result.answered());
                out.put("message", result.message());
            }
            default -> throw new BusinessException("未知的查询工具：" + toolCode);
        }
        return out;
    }

    /** 统一行结构，前端无需按工具区分渲染 */
    private Map<String, Object> row(Object id, String primary, String secondary, String tertiary) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id);
        row.put("primary", primary == null ? "" : primary);
        row.put("secondary", secondary == null ? "" : secondary);
        row.put("tertiary", tertiary == null ? "" : tertiary);
        return row;
    }

    private Map<String, Object> tool(String code, String name, String description, String source) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", code);
        map.put("name", name);
        map.put("description", description);
        map.put("source", source);
        return map;
    }
}
