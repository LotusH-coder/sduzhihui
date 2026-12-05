package cn.edu.sdu.assistant.ai.service;

import cn.edu.sdu.assistant.academic.service.AcademicService;
import cn.edu.sdu.assistant.assessment.service.AssessmentService;
import cn.edu.sdu.assistant.calendar.entity.CalendarEvent;
import cn.edu.sdu.assistant.calendar.mapper.CalendarEventMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.course.entity.Course;
import cn.edu.sdu.assistant.course.mapper.CourseMapper;
import cn.edu.sdu.assistant.experiment.entity.ExperimentProject;
import cn.edu.sdu.assistant.experiment.entity.ExperimentTask;
import cn.edu.sdu.assistant.experiment.service.ExperimentService;
import cn.edu.sdu.assistant.information.dto.InformationCreateRequest;
import cn.edu.sdu.assistant.information.entity.CampusInformation;
import cn.edu.sdu.assistant.information.entity.InformationSource;
import cn.edu.sdu.assistant.information.mapper.CampusInformationMapper;
import cn.edu.sdu.assistant.information.mapper.InformationSourceMapper;
import cn.edu.sdu.assistant.information.service.InformationFetchService;
import cn.edu.sdu.assistant.information.service.InformationService;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeAskResult;
import cn.edu.sdu.assistant.knowledge.service.KnowledgeService;
import cn.edu.sdu.assistant.task.entity.TodoTask;
import cn.edu.sdu.assistant.task.mapper.TodoTaskMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.Objects;
import java.util.Comparator;

/**
 * AI 助手只读查询工具集。
 * 所有结果都是对本人数据的实时检索，不做任何模型生成、不编造内容；
 * 每个工具返回统一行结构（id/primary/secondary/tertiary）并标注数据来源，便于用户核对。
 */
@Service
@RequiredArgsConstructor
public class AiQueryService {
    private static final int RESULT_LIMIT = 10;
    /** 带关键词查课程时放宽上限，避免常用课程被前 10 条截断 */
    private static final int COURSE_LIMIT_FILTERED = 50;

    private final TodoTaskMapper todos;
    private final CalendarEventMapper events;
    private final CampusInformationMapper information;
    private final InformationSourceMapper informationSources;
    private final InformationService informationService;
    private final InformationFetchService informationFetchService;
    private final AcademicService academicService;
    private final AssessmentService assessmentService;
    private final KnowledgeService knowledgeService;
    private final ExperimentService experimentService;
    private final CourseMapper courseMapper;

    /** 工具清单：供助手页展示与后续模型做工具注册（只读 8 + 写操作 8 = 16 个） */
    public List<Map<String, Object>> tools() {
        List<Map<String, Object>> tools = new ArrayList<>();
        // —— 只读查询（8 个） ——
        tools.add(tool("TODO", "待办查询", "查询我的待办任务（可按标题关键词过滤）", "待办中心 todo_task（本人数据）"));
        tools.add(tool("SCHEDULE", "日程查询", "查询未来日程与提醒（可按标题关键词过滤）", "日历中心 calendar_event（本人数据）"));
        tools.add(tool("INFORMATION", "信息待处理", "查询信息收件箱中待确认与 7 天内截止的条目，支持按状态/分类过滤", "信息中心 campus_information（本人数据）"));
        tools.add(tool("INFORMATION_SOURCES", "信息源列表", "查询我配置的所有信息抓取源（通知网站等）", "信息中心 information_source（本人数据）"));
        tools.add(tool("ACADEMIC", "学业概览", "查询学分修读进度、加权平均分与可按课程名过滤的成绩", "学业中心培养方案与成绩单（本人数据）"));
        tools.add(tool("ASSESSMENT", "综测查询", "查询我的综合评价成绩、各项素养分、德育与综测记录（本人数据）", "综测中心 assessment_record（本人数据）"));
        tools.add(tool("KNOWLEDGE", "知识库检索", "按关键词检索我的知识库文档片段", "知识库 knowledge_document（本人数据）"));
        tools.add(tool("EXPERIMENT", "实验项目查询", "查询我的实验项目、实验任务、目标与要求（可按名称关键词过滤）", "实验中心 experiment_project/task（本人数据）"));
        tools.add(tool("COURSE", "课程列表", "查询我课表里的课程及课程 ID（可按课程名过滤）；创建实验项目需要用到 courseId", "课程中心 course（本人数据）"));
        // —— 写操作（8 个） ——
        tools.add(tool("EXPERIMENT_CREATE_PROJECT", "创建实验项目", "在课程下创建一个新的实验项目，包含名称/课程/说明", "实验中心 experiment_project（本人数据，写入）"));
        tools.add(tool("EXPERIMENT_CREATE_TASK", "创建实验任务", "在指定实验项目下新建实验任务，可指定目标/内容/要求/截止时间", "实验中心 experiment_task（本人数据，写入）"));
        tools.add(tool("EXPERIMENT_UPDATE_STATUS", "更新实验任务状态", "把某个实验任务标记为 TODO / IN_PROGRESS / COMPLETED / BLOCKED", "实验中心 experiment_task（本人数据，写入）"));
        tools.add(tool("TODO_CREATE", "创建待办", "新增一条待办任务，可指定优先级、截止时间、描述", "待办中心 todo_task（本人数据，写入）"));
        tools.add(tool("INFORMATION_CREATE", "录入信息", "把一段通知文本粘贴进收件箱，AI 会自动抽取字段和打标签", "信息中心 campus_information（本人数据，写入）"));
        tools.add(tool("INFORMATION_CONVERT", "信息转待办/日程", "把一条已入库的信息转为待办任务或日历事件", "信息中心 + 待办/日历（本人数据，写入）"));
        tools.add(tool("INFORMATION_FETCH", "抓取信息源", "手动触发某个信息源的网络抓取，把新通知拉进收件箱", "信息中心 information_source（本人数据，写入）"));
        tools.add(tool("INFORMATION_ADD_SOURCE", "添加信息源", "新增一个自动抓取的通知网站来源", "信息中心 information_source（本人数据，写入）"));
        return tools;
    }

    /** 执行只读查询；鉴权由拦截器保证，此处再校验当前用户上下文 */
    public Map<String, Object> invoke(String code, String keyword) {
        return invoke(code, keyword, Map.of());
    }

    /** 执行只读查询（带额外参数，如 INFORMATION 的 status/category） */
    public Map<String, Object> invoke(String code, String keyword, Map<String, Object> args) {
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
                String statusArg = str(args.get("status"), "");
                String categoryArg = str(args.get("category"), "");
                boolean useDefaultStatus = statusArg.isBlank() || "PENDING".equalsIgnoreCase(statusArg);
                List<CampusInformation> rows = information.selectList(Wrappers.<CampusInformation>lambdaQuery()
                        .eq(CampusInformation::getUserId, userId)
                        .eq(useDefaultStatus, CampusInformation::getProcessStatus, "PENDING")
                        .eq(!categoryArg.isBlank(), CampusInformation::getCategory, categoryArg)
                        .like(filtered, CampusInformation::getTitle, kw)
                        .orderByAsc(CampusInformation::getDeadlineAt)
                        .last("LIMIT " + RESULT_LIMIT));
                List<Map<String, Object>> items = rows.stream()
                        .map(i -> row(i.getId(), i.getTitle(),
                                i.getDeadlineAt() == null ? "未识别截止时间" : "截止 " + i.getDeadlineAt().toString().replace('T', ' '),
                                (i.getCategory() == null ? "" : i.getCategory()) + " · " + (i.getProcessStatus() == null ? "" : i.getProcessStatus())))
                        .toList();
                out.put("source", "信息中心（实时查询，非 AI 生成）");
                out.put("items", items);
                out.put("count", items.size());
            }
            case "INFORMATION_SOURCES" -> {
                List<InformationSource> rows = informationSources.selectList(Wrappers.<InformationSource>lambdaQuery()
                        .eq(InformationSource::getUserId, userId)
                        .orderByAsc(InformationSource::getId));
                List<Map<String, Object>> items = rows.stream()
                        .map(s -> row(s.getId(), "信息源：" + s.getName(),
                                s.getSourceType() + " · " + (s.getEnabled() != null && s.getEnabled() == 1 ? "已启用" : "未启用"),
                                s.getSourceUrl() == null ? "" : s.getSourceUrl()))
                        .toList();
                out.put("source", "信息中心来源列表（实时查询，非 AI 生成）");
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
            case "ASSESSMENT" -> {
                // AssessmentService.overview() 内部按 UserContext 严格隔离本人数据
                var overview = assessmentService.overview(null);
                List<Map<String, Object>> items = new ArrayList<>();
                var calculation = overview.calculation();
                items.add(row(0L, "综合评价学年 " + overview.academicYear(),
                        "学业分 " + overview.academicScore() + " × 90% + 素养分 " + calculation.abilityScore() + " × 10%",
                        "综合成绩 " + calculation.comprehensiveScore() + " · 规则版本 " + overview.rules().ruleVersion()));
                if (calculation.categories() != null) {
                    for (var c : calculation.categories()) {
                        items.add(row(0L, "素养：" + c.name(),
                                "得分 " + c.score() + " / 上限 " + c.cap(),
                                "基础 " + c.baseScore() + " / " + c.baseCap() + " · 成果 " + c.achievementScore() + " / " + c.achievementCap()));
                    }
                }
                if (calculation.moral() != null) {
                    var moral = calculation.moral();
                    items.add(row(0L, "德育：" + moral.grade(),
                            "得分 " + moral.score(),
                            "记实70 - 扣分" + moral.deduction() + " + 互评" + moral.peerReview() + " + 教师评议" + moral.teacherReview()));
                }
                if (overview.records() != null) {
                    for (var r : overview.records()) {
                        if (filtered && !(text(r.getItemCode()) + " " + text(r.getNote()) + " " + text(r.getCategoryCode()))
                                .toLowerCase(Locale.ROOT).contains(kw.toLowerCase(Locale.ROOT))) continue;
                        items.add(row(r.getId(), "综测记录：" + text(r.getItemCode()),
                                "类别 " + text(r.getCategoryCode()) + " · 得分 " + r.getScore() + " · 状态 " + text(r.getStatus()),
                                text(r.getNote()).isBlank() ? "（无备注）" : text(r.getNote())));
                        if (items.size() >= RESULT_LIMIT) break;
                    }
                }
                out.put("source", "综测中心（实时查询，非 AI 生成）");
                out.put("items", items);
                out.put("count", items.size());
                out.put("note", overview.note());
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
            case "EXPERIMENT" -> {
                // ExperimentService.list() 内部按 UserContext 严格隔离本人项目
                List<Map<String, Object>> items = experimentItems(kw, true);
                // 用户常以问句形式提问（如「我的实验任务目标是什么」），整串过滤易落空；
                // 关键词无命中时退化为本人全部实验摘要，交由模型依据真实资料判断，不编造。
                if (items.isEmpty() && filtered) items = experimentItems(kw, false);
                out.put("source", "实验中心（实时查询，非 AI 生成）");
                out.put("items", items);
                out.put("count", items.size());
            }
            case "COURSE" -> {
                // 课程表是本系统里 courseId 的权威来源；创建实验项目、绑定成绩都依赖它
                // 课程多时按名称排序会把常用课程挤出前 10 条：有关键词时放宽上限；无关键词时优先有实验项目的课程
                List<Course> rows = courseMapper.selectList(Wrappers.<Course>lambdaQuery()
                        .eq(Course::getUserId, userId)
                        .like(filtered, Course::getCourseName, kw)
                        .orderByDesc(Course::getSemester)
                        .orderByAsc(Course::getCourseName)
                        .last("LIMIT " + (filtered ? COURSE_LIMIT_FILTERED : 200)));
                if (!filtered) {
                    Set<Long> withProjects = experimentService.list().stream()
                            .map(p -> p.project() == null ? null : p.project().getCourseId())
                            .filter(Objects::nonNull)
                            .collect(Collectors.toSet());
                    rows = rows.stream()
                            .sorted(Comparator
                                    .comparing((Course c) -> withProjects.contains(c.getId()) ? 0 : 1)
                                    .thenComparing(c -> text(c.getCourseName())))
                            .limit(RESULT_LIMIT)
                            .toList();
                }
                List<Map<String, Object>> items = rows.stream()
                        .map(c -> row(c.getId(),
                                "课程：" + text(c.getCourseName()) + "（courseId=" + c.getId() + "）",
                                "学期：" + text(c.getSemester()) + " · 学分：" + (c.getCredit() == null ? "未填" : c.getCredit()),
                                "教师：" + (text(c.getTeacher()).isBlank() ? "未填" : text(c.getTeacher()))))
                        .toList();
                out.put("source", "课程中心 course（实时查询，非 AI 生成）");
                out.put("hint", "创建实验项目时 courseId 必须取这里的 id");
                out.put("items", items);
                out.put("count", items.size());
            }
            default -> throw new BusinessException("未知的查询工具：" + toolCode);
        }
        return out;
    }

    /**
     * 执行写操作工具（供 ReAct 调用）。返回结果为统一 Map，调用方直接序列化为字符串喂回模型即可。
     * 所有操作均严格校验 UserContext，确保只能操作本人数据。
     */
    public Map<String, Object> execute(String code, Map<String, Object> params) {
        Long userId = UserContext.requireUserId();
        String toolCode = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tool", toolCode);
        out.put("byUserId", userId);
        try {
            switch (toolCode) {
                case "EXPERIMENT_CREATE_PROJECT" -> {
                    ExperimentProject p = new ExperimentProject();
                    p.setName(str(params.get("name"), ""));
                    String desc = str(params.get("description"), "");
                    p.setDescription(desc.isBlank() ? null : desc);
                    Object courseId = params.get("courseId");
                    if (courseId == null || str(courseId, "").isBlank()) {
                        out.put("success", false);
                        out.put("message", "缺少 courseId：请先调用 COURSE 工具查询本人课程，用返回的 id 作为 courseId");
                        return out;
                    }
                    Long cid = parseLong(courseId);
                    p.setCourseId(cid);
                    // 校验课程归属，失败时给出可执行提示，避免模型盲目重试
                    Course owned = courseMapper.selectById(cid);
                    if (owned == null || !userId.equals(owned.getUserId())) {
                        out.put("success", false);
                        out.put("message", "courseId=" + cid + " 不是你的课程：请调用 COURSE 工具获取正确的课程 id 后重试");
                        return out;
                    }
                    ExperimentProject created = experimentService.createProject(p);
                    out.put("createdProject", Map.of("id", created.getId(), "name", created.getName()));
                    out.put("message", "实验项目「" + created.getName() + "」创建成功");
                }
                case "EXPERIMENT_CREATE_TASK" -> {
                    ExperimentTask t = new ExperimentTask();
                    t.setProjectId(parseLong(params.get("projectId")));
                    t.setName(str(params.get("name"), ""));
                    String status = str(params.get("status"), "TODO");
                    t.setStatus(status.isBlank() ? "TODO" : status);
                    t.setObjective(str(params.get("objective"), "").isBlank() ? null : str(params.get("objective"), ""));
                    t.setContent(str(params.get("content"), "").isBlank() ? null : str(params.get("content"), ""));
                    t.setRequirements(str(params.get("requirements"), "").isBlank() ? null : str(params.get("requirements"), ""));
                    t.setEnvironment(str(params.get("environment"), "").isBlank() ? null : str(params.get("environment"), ""));
                    ExperimentTask created = experimentService.createTask(t);
                    out.put("createdTask", Map.of("id", created.getId(), "name", created.getName(),
                            "status", str(created.getStatus(), "")));
                    out.put("message", "实验任务「" + created.getName() + "」创建成功，状态 " + created.getStatus());
                }
                case "EXPERIMENT_UPDATE_STATUS" -> {
                    Long taskId = parseLong(params.get("taskId"));
                    String status = str(params.get("status"), "IN_PROGRESS");
                    ExperimentTask updated = experimentService.updateStatus(taskId, status);
                    out.put("updatedTask", Map.of("id", updated.getId(), "name", updated.getName(),
                            "status", str(updated.getStatus(), "")));
                    out.put("message", "实验任务「" + updated.getName() + "」已更新状态为 " + updated.getStatus());
                }
                case "TODO_CREATE" -> {
                    TodoTask task = new TodoTask();
                    task.setUserId(userId);
                    task.setTitle(str(params.get("title"), ""));
                    String desc = str(params.get("description"), "");
                    task.setDescription(desc.isBlank() ? null : desc);
                    String priority = str(params.get("priority"), "MEDIUM");
                    task.setPriority(priority.isBlank() ? "MEDIUM" : priority);
                    Object dueAt = params.get("dueAt");
                    if (dueAt != null) task.setDueAt(parseDateTime(str(dueAt, "")));
                    todos.insert(task);
                    out.put("createdTodo", Map.of("id", task.getId(), "title", task.getTitle(),
                            "priority", str(task.getPriority(), "")));
                    out.put("message", "待办「" + task.getTitle() + "」创建成功");
                }
                case "INFORMATION_CREATE" -> {
                    String title = str(params.get("title"), "");
                    String content = str(params.get("content"), "");
                    if (title.isBlank() && content.isBlank()) throw new BusinessException("标题和正文不能同时为空");
                    InformationCreateRequest req = new InformationCreateRequest(title.isBlank() ? null : title,
                            content.isBlank() ? null : content,
                            str(params.get("originalUrl"), "").isBlank() ? null : str(params.get("originalUrl"), ""),
                            str(params.get("category"), "").isBlank() ? null : str(params.get("category"), ""));
                    var view = informationService.createFromText(req);
                    out.put("createdInformation", Map.of("id", view.id(), "title", view.title()));
                    out.put("message", "信息「" + view.title() + "」已录入收件箱，AI 自动打标签已触发");
                }
                case "INFORMATION_CONVERT" -> {
                    Long infoId = parseLong(params.get("informationId"));
                    String target = str(params.get("target"), "TODO");
                    if (!"TODO".equalsIgnoreCase(target) && !"CALENDAR".equalsIgnoreCase(target)) {
                        throw new BusinessException("target 只能是 TODO 或 CALENDAR");
                    }
                    var result = informationService.convert(infoId, target.toUpperCase(Locale.ROOT));
                    out.put("convertResult", result);
                    out.put("message", "信息 id=" + infoId + " 已转为" + ("TODO".equalsIgnoreCase(target) ? "待办" : "日程")
                            + "，新建 id=" + result.get("id"));
                }
                case "INFORMATION_FETCH" -> {
                    Long sourceId = parseLong(params.get("sourceId"));
                    // 鉴权：source 必须属于当前用户
                    InformationSource src = informationSources.selectById(sourceId);
                    if (src == null || !userId.equals(src.getUserId())) {
                        throw new BusinessException("信息源不存在或无权访问");
                    }
                    var result = informationFetchService.fetch(sourceId);
                    out.put("fetchResult", result);
                    out.put("message", "信息源「" + src.getName() + "」抓取完成");
                }
                case "INFORMATION_ADD_SOURCE" -> {
                    String name = str(params.get("name"), "");
                    String url = str(params.get("sourceUrl"), "");
                    if (name.isBlank() || url.isBlank()) throw new BusinessException("名称和网址不能为空");
                    var source = informationService.addSource(new cn.edu.sdu.assistant.information.dto.SourceRequest(name, url, null));
                    out.put("createdSource", Map.of("id", source.getId(), "name", source.getName()));
                    out.put("message", "信息源「" + source.getName() + "」添加成功");
                }
                default -> throw new BusinessException("未知的写操作工具：" + toolCode);
            }
            out.put("success", true);
        } catch (BusinessException e) {
            out.put("success", false);
            out.put("message", "操作失败：" + e.getMessage());
        } catch (Exception e) {
            out.put("success", false);
            out.put("message", "操作异常：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
        return out;
    }

    private String str(Object value, String fallback) {
        if (value == null) return fallback;
        String s = String.valueOf(value).trim();
        return s.isBlank() ? fallback : s;
    }

    private Long parseLong(Object value) {
        if (value instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(value).trim()); }
        catch (NumberFormatException e) { throw new BusinessException("数值参数格式错误：" + value); }
    }

    /** 宽松解析 ISO 格式日期，接受 yyyy-MM-dd / yyyy-MM-dd'T'HH:mm 两种 */
    private LocalDateTime parseDateTime(String value) {
        if (value == null || value.isBlank()) return null;
        String s = value.trim();
        try { return LocalDateTime.parse(s, DateTimeFormatter.ISO_LOCAL_DATE_TIME); }
        catch (DateTimeParseException ignored) {}
        try { return LocalDateTime.parse(s + "T00:00:00", DateTimeFormatter.ISO_LOCAL_DATE_TIME); }
        catch (DateTimeParseException ignored) {}
        throw new BusinessException("无法解析日期时间：" + s);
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

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /** 汇总本人实验项目与任务为统一行结构；filtered=true 时按关键词过滤。 */
    private List<Map<String, Object>> experimentItems(String keyword, boolean filtered) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (var project : experimentService.list()) {
            String projectName = project.project() == null ? "" : text(project.project().getName());
            String courseName = text(project.courseName());
            String description = project.project() == null ? "" : text(project.project().getDescription());
            Long projectId = project.project() == null ? 0L : project.project().getId();
            Long courseId = project.project() == null ? null : project.project().getCourseId();
            boolean projectMatch = !filtered || containsAny(projectName + " " + courseName + " " + description, keyword);
            if (projectMatch) {
                Map<String, Object> projectRow = row(projectId,
                        "实验项目：" + projectName,
                        "课程：" + courseName + "（courseId=" + (courseId == null ? "未知" : courseId) + "）· 任务 " + project.summary().taskTotal() + " 项 · 进度 " + project.summary().progress() + "%",
                        description.isBlank() ? "（项目未填写说明）" : description);
                projectRow.put("projectId", projectId);
                projectRow.put("courseId", courseId);
                items.add(projectRow);
            }
            if (project.tasks() != null) {
                for (var task : project.tasks()) {
                    String taskName = text(task.getName());
                    String detail = joinNonBlank(task.getObjective(), task.getContent(), task.getRequirements(), task.getEnvironment());
                    if (filtered && !projectMatch && !containsAny(taskName + " " + detail, keyword)) continue;
                    Map<String, Object> taskRow = row(task.getId(), "实验任务：" + taskName,
                            "所属项目：" + projectName + "（projectId=" + projectId + "）· 状态：" + text(task.getStatus()),
                            detail.isBlank() ? "（该任务未填写目标/内容/要求）" : detail);
                    taskRow.put("taskId", task.getId());
                    taskRow.put("projectId", projectId);
                    items.add(taskRow);
                    if (items.size() >= RESULT_LIMIT) break;
                }
            }
            if (items.size() >= RESULT_LIMIT) break;
        }
        return items;
    }

    /** 关键词命中：整词包含即可，避免插件式搜索引入无关结果 */
    private boolean containsAny(String haystack, String keyword) {
        if (keyword == null || keyword.isBlank()) return true;
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
    }

    /** 合并实验任务的目标/内容/要求/环境，跳过空值，不补写不存在的说明 */
    private String joinNonBlank(String... values) {
        StringBuilder sb = new StringBuilder();
        for (String value : values) {
            if (value == null || value.isBlank()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(value.trim());
        }
        return sb.toString();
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
