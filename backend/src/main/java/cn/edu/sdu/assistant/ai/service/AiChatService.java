package cn.edu.sdu.assistant.ai.service;

import cn.edu.sdu.assistant.ai.dto.AiChatResult;
import cn.edu.sdu.assistant.ai.dto.AiChatSource;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeAskResult;
import cn.edu.sdu.assistant.knowledge.service.KnowledgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 助手问答：
 *  1. ReAct 模式（写操作意图）→ 模型自主选择工具并执行，支持读 + 写；
 *  2. 单轮 RAG 模式（只读查询）→ 先检索本人知识库与相关业务数据，再让模型仅依据片段回答。
 *
 * 所有业务数据操作均严格走 AiQueryService.invoke/execute，不绕过 UserContext 鉴权。
 */
@Service
@RequiredArgsConstructor
public class AiChatService {
    private static final int MAX_QUESTION_LENGTH = 300;
    private static final int MAX_CONTEXT_ITEMS = 8;

    private static final String REACT_SYSTEM_PROMPT = """
            你是山东大学学生的个人学习助手，通过调用工具回答问题并执行用户要求的操作。
            必须遵守：
            1. 能调用工具时优先调用工具，不得编造不存在的信息或结果。
            2. 所有操作都是实时查询和写入，结果来自你调用的工具，回答中要简明扼要地说清楚做了什么、得到了什么。
            3. 执行写操作前先确认当前状态——不知道 projectId/taskId 时先用查询工具拿到，不要猜。
            4. 用中文回答，简洁分点。执行成功就告知结果，失败就如实说明失败原因，不编造。
            """;

    private static final String SYSTEM_PROMPT = """
            你是山东大学学生的个人学习助手。你只能依据用户消息中提供的「资料」回答。
            必须遵守：
            1. 不得使用资料以外的知识，不得编造事实、时间、数字或来源。
            2. 资料不足以回答时，直接说明"现有资料不足以回答"，并指出还缺少什么。
            3. 引用资料时用【编号】标注出处，编号必须与资料编号一致。
            4. 用中文回答，简洁分点，不输出 Markdown 标题。
            """;

    /** 未检索到个人资料时使用的通用问答提示词：允许模型用自身知识正常作答 */
    private static final String GENERAL_SYSTEM_PROMPT = """
            你是山东大学学生的个人学习助手。
            当前用户的知识库与个人数据中没有检索到与该问题相关的资料，请直接使用你自己的知识正常回答。
            必须遵守：
            1. 正常、完整地解答问题，不要以"资料不足"为由拒绝回答。
            2. 不要虚构来源、附件或用户个人数据，也不要声称答案来自用户的知识库。
            3. 用中文回答，简洁分点，不输出 Markdown 标题。
            """;

    private final KnowledgeService knowledgeService;
    private final AiQueryService queryService;
    private final AiChatClient ai;

    public AiChatResult chat(String question) {
        String q = question == null ? "" : question.trim();
        if (q.isBlank()) throw new BusinessException("请输入问题");
        if (q.length() > MAX_QUESTION_LENGTH) q = q.substring(0, MAX_QUESTION_LENGTH);

        // 写操作意图 → ReAct 模式
        if (isWriteIntent(q)) return reactChat(q);

        // 只读查询 → 原来的单轮 RAG 模式
        return ragChat(q);
    }

    // ========== 单轮 RAG 模式（只读查询） ==========

    private AiChatResult ragChat(String q) {
        List<AiChatSource> sources = new ArrayList<>();
        StringBuilder context = new StringBuilder();

        // 1) 知识库片段：与问题最相关的真实内容
        KnowledgeAskResult ask = knowledgeService.ask(q);
        for (var source : ask.sources()) {
            addSource(sources, context, "KNOWLEDGE", source.documentId(),
                    "知识库《" + safe(source.title()) + "》", safe(source.snippet()),
                    source.attachmentId(), source.originalName());
        }

        // 2) 按问题意图补充一类业务数据（待办/日程/信息/学业/综测/实验），作为带来源的上下文
        String tool = route(q);
        if (tool != null) {
            try {
                Map<String, Object> data = queryService.invoke(tool, "");
                Object rawItems = data.get("items");
                // 综测/实验需要多项并列数据才能完整分析；其他工具沿用 3 条以免冲淡知识库片段。
                int businessLimit = ("ASSESSMENT".equals(tool) || "EXPERIMENT".equals(tool))
                        ? MAX_CONTEXT_ITEMS : 3;
                if (rawItems instanceof List<?> items) {
                    int added = 0;
                    for (Object raw : items) {
                        if (added >= businessLimit) break;
                        if (!(raw instanceof Map<?, ?> item)) continue;
                        String primary = text(item.get("primary"));
                        String secondary = text(item.get("secondary"));
                        String tertiary = text(item.get("tertiary"));
                        String snippet = (secondary + " " + tertiary).trim();
                        addSource(sources, context, tool, asLong(item.get("id")),
                                toolLabel(tool) + "：" + primary, snippet, null, null);
                        added++;
                    }
                }
            } catch (RuntimeException ignored) {
                // 业务数据只是补充，失败不影响知识库问答
            }
        }

        String provider = ai.provider();
        String model = ai.model();
        if (sources.isEmpty()) {
            // 命中个人数据意图但库内确实没有记录：如实告知
            if (tool != null) {
                return new AiChatResult(q, false, false, null,
                        "已在你的个人数据中检索「" + toolLabel(tool)
                                + "」，但当前没有找到相关记录。此为实时查询结果，未检索到内容的模块不会由 AI 编造。",
                        List.of(), provider, model);
            }
            // 未命中本人知识库/业务数据：改用模型自身知识正常回答
            if (!ai.configured()) {
                return new AiChatResult(q, false, false, null,
                        "在你的知识库与个人数据中没有找到与该问题相关的内容，且 AI 模型尚未配置，暂时无法作答。可先上传课件或笔记后再试。",
                        List.of(), provider, model);
            }
            Optional<String> general = ai.chat(GENERAL_SYSTEM_PROMPT, q, 1200);
            if (general.isEmpty()) {
                return new AiChatResult(q, false, false, null,
                        "未在你的资料中找到相关内容，且 AI 调用失败，请稍后重试。",
                        List.of(), provider, model);
            }
            return new AiChatResult(q, true, true, general.get(),
                    "未在你的知识库中找到直接相关的资料，以下为模型的通用回答，请注意核对。",
                    List.of(), provider, model);
        }
        if (!ai.configured()) {
            return new AiChatResult(q, false, false, null,
                    "AI 模型尚未配置，已为你返回真实检索来源，请自行核对。",
                    sources, provider, model);
        }

        String userPrompt = context + "\n问题：" + q + "\n请依据以上资料回答，并在句末标注引用编号。";
        Optional<String> reply = ai.chat(SYSTEM_PROMPT, userPrompt, 1200);
        if (reply.isEmpty()) {
            return new AiChatResult(q, false, false, null,
                    "AI 调用失败，已返回检索来源，请稍后重试或直接查看来源片段。",
                    sources, provider, model);
        }
        return new AiChatResult(q, true, true, reply.get(),
                "回答基于你的知识库与个人数据生成，请以来源原文为准。", sources, provider, model);
    }

    // ========== ReAct 模式 ==========

    private AiChatResult reactChat(String q) {
        String provider = ai.provider();
        String model = ai.model();
        if (!ai.configured()) {
            return new AiChatResult(q, false, false, null,
                    "AI 模型尚未配置，无法执行多步操作。请先配置 AI_API_KEY 后重试。",
                    List.of(), provider, model);
        }

        List<Map<String, Object>> tools = buildTools();
        AiChatClient.ReactResult result = ai.react(tools, REACT_SYSTEM_PROMPT, q, 1200,
                (toolName, args) -> dispatch(toolName, args));

        List<Map<String, Object>> traces = new ArrayList<>();
        for (var trace : result.traces()) {
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("step", trace.step());
            t.put("tool", trace.tool());
            t.put("args", trace.args());
            t.put("result", trace.result());
            traces.add(t);
        }

        String answer = result.finalAnswer() == null ? "" : result.finalAnswer().trim();
        boolean answered = result.success() && !answer.isBlank();
        String note = result.success() ? null : result.note();
        String message = note != null ? ("执行未完成：" + note) :
                (answered ? "已执行完成，回答来自模型的多步工具调用结果。" : "执行完成但模型未返回文本回答");

        return new AiChatResult(q, answered, true, answer, message, List.of(), provider, model, traces);
    }

    /** ReAct 执行器：根据工具名分流到 queryService.invoke / execute */
    private Object dispatch(String toolName, Map<String, Object> args) {
        String name = toolName == null ? "" : toolName.trim().toUpperCase(Locale.ROOT);
        // 写操作工具
        if (name.equals("EXPERIMENT_CREATE_PROJECT") || name.equals("EXPERIMENT_CREATE_TASK")
                || name.equals("EXPERIMENT_UPDATE_STATUS") || name.equals("TODO_CREATE")
                || name.equals("INFORMATION_CREATE") || name.equals("INFORMATION_CONVERT")
                || name.equals("INFORMATION_FETCH") || name.equals("INFORMATION_ADD_SOURCE")) {
            return queryService.execute(name, args);
        }
        // 只读查询工具：优先走三参重载以传递 status/category 等过滤条件
        String keyword = args == null ? "" : Optional.ofNullable((String) args.get("keyword")).orElse("");
        return queryService.invoke(name, keyword, args == null ? Map.of() : args);
    }

    /** 写操作意图识别：命中任一则进 ReAct。
     *  每个 pattern 是完整正则，用括号包住以便在外面拼 .*xxx.* 时语义正确。 */
    private boolean isWriteIntent(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        String[] patterns = {
                "(创建|新建|新增|添加|建|安排|布置|录入|粘贴|上传)",
                "(标记|设为|改成|设置).*(已完成|进行中|已开始|完成了|已做|待开始|待处理|阻塞|卡住|TODO|IN_PROGRESS|COMPLETED|BLOCKED)",
                "(提交|报送|上报).*(综测|材料|申请|实验|任务|作业)",
                "(修改|更新|调整|改动).*(实验|任务|项目|待办|课程|安排|状态|信息|标签)",
                "(加入|加到|放进|添加|转为|变成).*(待办|日程|日历|任务|收件箱)",
                "(帮我).*(创建|建|新建|安排|加|写|做|设|改|更新|提交|生成|录入|粘贴|转|抓取|添加)",
                "(生成|写).*(报告|总结|计划|清单)",
                "(抓取|刷新|更新).*(信息源|通知源|收件箱|公告)"
        };
        for (String p : patterns) {
            if (s.matches("(?s).*" + p + ".*")) return true;
        }
        return false;
    }

    // ========== 工具 schema 构建 ==========

    private List<Map<String, Object>> buildTools() {
        List<Map<String, Object>> tools = new ArrayList<>();
        // —— 只读查询（8 个） ——
        tools.add(toolDef("TODO", "待办查询", "查询我的待办任务，可按标题关键词过滤",
                Map.of("keyword", obj("string", "可选，标题关键词，不填返回全部待办"))));
        tools.add(toolDef("SCHEDULE", "日程查询", "查询未来日程与提醒，可按标题关键词过滤",
                Map.of("keyword", obj("string", "可选，标题关键词"))));
        tools.add(toolDef("INFORMATION", "信息待处理", "查询信息收件箱中的条目。默认只看 PENDING，可通过 status/category 过滤",
                Map.of(
                        "keyword", obj("string", "可选，标题关键词"),
                        "status", obj("string", "可选，处理状态过滤：PENDING/PROCESSED/REGISTERED/DONE/ARCHIVED/EXPIRED"),
                        "category", obj("string", "可选，分类过滤：NOTICE/LECTURE/COMPETITION/RECRUIT/SCHOLARSHIP/TRAINING/MEETING/ACADEMIC")
                )));
        tools.add(toolDef("INFORMATION_SOURCES", "信息源列表", "查询我配置的所有信息抓取源（通知网站等）",
                Map.of()));
        tools.add(toolDef("ACADEMIC", "学业概览", "查询学分修读进度、加权平均分、加权绩点与各科成绩",
                Map.of("keyword", obj("string", "可选，课程名关键词"))));
        tools.add(toolDef("ASSESSMENT", "综测查询", "查询我的综合评价成绩、各项素养分、德育与综测记录",
                Map.of("keyword", obj("string", "可选，记录编号或类别关键词"))));
        tools.add(toolDef("KNOWLEDGE", "知识库检索", "按关键词检索我的知识库文档片段",
                Map.of("keyword", required("string", "必填，检索关键词"))));
        tools.add(toolDef("EXPERIMENT", "实验项目查询", "查询我的实验项目、任务、目标与要求；返回里的 courseId 可直接用于创建实验项目",
                Map.of("keyword", obj("string", "可选，按项目/任务名称/描述关键词过滤"))));
        tools.add(toolDef("COURSE", "课程查询", "查询我课表里的课程及其 courseId。创建实验项目前必须先用它拿到正确 courseId",
                Map.of("keyword", obj("string", "可选，按课程名称关键词过滤"))));
        // —— 写操作（8 个） ——
        tools.add(toolDef("EXPERIMENT_CREATE_PROJECT", "创建实验项目",
                "在课程下创建一个新的实验项目。courseId 必填且必须来自 COURSE 工具的返回 id，不要用成绩记录 ID 或项目 ID 代替。",
                Map.of(
                        "name", required("string", "必填，实验项目名称，如「网络协议分析实验」"),
                        "courseId", required("integer", "必填，课程 ID；先调用 COURSE 工具（或 EXPERIMENT 返回里的 courseId）获取，不能用成绩记录 id"),
                        "description", obj("string", "可选，项目说明")
                )));
        tools.add(toolDef("EXPERIMENT_CREATE_TASK", "创建实验任务",
                "在指定实验项目下新建一个任务。先查 EXPERIMENT 拿到 projectId，不要自己猜。",
                Map.of(
                        "projectId", required("integer", "必填，所属实验项目的 ID"),
                        "name", required("string", "必填，任务名称"),
                        "status", obj("string", "可选，初始状态，默认 TODO；可选 TODO/IN_PROGRESS/COMPLETED/BLOCKED"),
                        "objective", obj("string", "可选，任务目标"),
                        "content", obj("string", "可选，任务内容"),
                        "requirements", obj("string", "可选，任务要求"),
                        "environment", obj("string", "可选，运行环境/前置条件"),
                        "deadlineAt", obj("string", "可选，截止时间，ISO 格式 yyyy-MM-ddTHH:mm 或 yyyy-MM-dd")
                )));
        tools.add(toolDef("EXPERIMENT_UPDATE_STATUS", "更新实验任务状态",
                "把某个实验任务的状态改为指定值。先查 EXPERIMENT 拿到 taskId。系统只允许四种状态：TODO / IN_PROGRESS / DONE / BLOCKED，已完成用 DONE 表示。",
                Map.of(
                        "taskId", required("integer", "必填，实验任务的 ID"),
                        "status", required("string", "必填，新状态。允许值：TODO（待开始）、IN_PROGRESS（进行中）、DONE（已完成）、BLOCKED（阻塞）。已完成请用 DONE，不要用 COMPLETED")
                )));
        tools.add(toolDef("TODO_CREATE", "创建待办",
                "新增一条待办任务。",
                Map.of(
                        "title", required("string", "必填，待办标题"),
                        "description", obj("string", "可选，待办描述"),
                        "priority", obj("string", "可选，优先级 LOW / MEDIUM / HIGH，默认 MEDIUM"),
                        "dueAt", obj("string", "可选，截止时间，ISO 格式")
                )));
        tools.add(toolDef("INFORMATION_CREATE", "录入信息",
                "把一段通知文本粘贴进收件箱，AI 会自动抽取字段、打标签和查重。标题和正文至少填一个。",
                Map.of(
                        "title", obj("string", "可选，通知标题"),
                        "content", obj("string", "可选，通知正文（粘贴全文）"),
                        "originalUrl", obj("string", "可选，原始网页地址"),
                        "category", obj("string", "可选，已知分类：NOTICE/LECTURE/COMPETITION/RECRUIT/SCHOLARSHIP/TRAINING/MEETING/ACADEMIC")
                )));
        tools.add(toolDef("INFORMATION_CONVERT", "信息转待办/日程",
                "把一条已入库的信息转为待办任务或日历事件。先查 INFORMATION 拿到 informationId。",
                Map.of(
                        "informationId", required("integer", "必填，信息的 ID"),
                        "target", required("string", "必填，转换目标：TODO（待办）或 CALENDAR（日程）")
                )));
        tools.add(toolDef("INFORMATION_FETCH", "抓取信息源",
                "手动触发某个信息源的网络抓取，把新通知拉进收件箱。先查 INFORMATION_SOURCES 拿到 sourceId。",
                Map.of("sourceId", required("integer", "必填，信息源 ID"))));
        tools.add(toolDef("INFORMATION_ADD_SOURCE", "添加信息源",
                "新增一个自动抓取的通知网站来源。",
                Map.of(
                        "name", required("string", "必填，信息源名称，如「软件学院通知公告」"),
                        "sourceUrl", required("string", "必填，通知列表页网址，需以 http:// 或 https:// 开头"),
                        "encoding", obj("string", "可选，网页编码，默认 UTF-8；中文网站常为 GB18030")
                )));
        return tools;
    }

    private Map<String, Object> toolDef(String name, String desc, String fullDesc, Map<String, Object> properties) {
        Map<String, Object> func = new LinkedHashMap<>();
        func.put("name", name);
        func.put("description", fullDesc.isBlank() ? desc : fullDesc);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("type", "object");
        params.put("properties", properties);
        List<String> requiredFields = new ArrayList<>();
        for (var entry : properties.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> m && Boolean.TRUE.equals(m.get("required"))) {
                requiredFields.add(entry.getKey());
            }
        }
        if (!requiredFields.isEmpty()) params.put("required", requiredFields);
        func.put("parameters", params);

        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", "function");
        tool.put("function", func);
        return tool;
    }

    private Map<String, Object> obj(String type, String desc) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("type", type);
        p.put("description", desc);
        // 可选字段不设置 required，让它默认不强制
        return p;
    }

    private Map<String, Object> required(String type, String desc) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("type", type);
        p.put("description", desc);
        // required 字段由 toolDef() 统一拼到顶层，不要在这里设
        return p;
    }

    // ========== 原有路由与辅助方法 ==========

    private String route(String question) {
        String q = question.toLowerCase(Locale.ROOT);
        // 「实验任务」属于实验数据而非待办，须在 TODO 之前判定
        if (q.matches("(?s).*(实验|课设|实验项目|实验任务|项目怎么做|该怎么做|如何做).*")) return "EXPERIMENT";
        if (q.matches("(?s).*(待办|任务|作业|ddl|截止|要做).*")) return "TODO";
        if (q.matches("(?s).*(日程|会议|安排|课表|上课|时间表).*")) return "SCHEDULE";
        // 「综测/综合素质/综合评价」须在 ACADEMIC 之前判定
        if (q.matches("(?s).*(综测|综合素质|综合评价|素养分|德育分|素质能力).*")) return "ASSESSMENT";
        if (q.matches("(?s).*(成绩|学分|绩点|均分|选课|课程).*")) return "ACADEMIC";
        if (q.matches("(?s).*(通知|报名|讲座|活动|信息|申请).*")) return "INFORMATION";
        return null;
    }

    private String toolLabel(String tool) {
        return switch (tool) {
            case "TODO" -> "待办";
            case "SCHEDULE" -> "日程";
            case "INFORMATION" -> "信息";
            case "ACADEMIC" -> "学业";
            case "ASSESSMENT" -> "综测";
            case "EXPERIMENT" -> "实验";
            default -> "数据";
        };
    }

    private void addSource(List<AiChatSource> sources, StringBuilder context, String type, Long id,
                           String title, String snippet, Long attachmentId, String originalName) {
        if (sources.size() >= MAX_CONTEXT_ITEMS) return;
        int index = sources.size() + 1;
        sources.add(new AiChatSource(type, id, title, snippet, attachmentId, originalName));
        context.append("【").append(index).append("】").append(title).append('\n')
                .append(snippet == null || snippet.isBlank() ? "（无正文片段）" : snippet)
                .append("\n\n");
    }

    private Long asLong(Object value) {
        if (value instanceof Number number) return number.longValue();
        try {
            return value == null ? null : Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
