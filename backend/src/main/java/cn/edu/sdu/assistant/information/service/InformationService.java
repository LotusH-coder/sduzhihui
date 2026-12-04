package cn.edu.sdu.assistant.information.service;

import cn.edu.sdu.assistant.calendar.entity.CalendarEvent;
import cn.edu.sdu.assistant.calendar.mapper.CalendarEventMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.file.entity.FileAttachment;
import cn.edu.sdu.assistant.file.mapper.FileAttachmentMapper;
import cn.edu.sdu.assistant.file.service.LocalFileService;
import cn.edu.sdu.assistant.importer.service.OcrService;
import cn.edu.sdu.assistant.information.dto.*;
import cn.edu.sdu.assistant.information.entity.CampusInformation;
import cn.edu.sdu.assistant.information.entity.InformationSource;
import cn.edu.sdu.assistant.information.entity.Tag;
import cn.edu.sdu.assistant.information.mapper.CampusInformationMapper;
import cn.edu.sdu.assistant.information.mapper.InformationSourceMapper;
import cn.edu.sdu.assistant.information.mapper.InformationTagMapper;
import cn.edu.sdu.assistant.information.mapper.TagMapper;
import cn.edu.sdu.assistant.task.entity.TodoTask;
import cn.edu.sdu.assistant.task.mapper.TodoTaskMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InformationService {
    private static final List<String> STATUSES = List.of("PENDING", "LATER", "REGISTERED", "DONE", "ARCHIVED", "EXPIRED");
    /** 在处理中但还未终态的状态，过期时会被自动转为 EXPIRED */
    private static final List<String> ACTIVE_STATUSES = List.of("PENDING", "LATER", "REGISTERED");

    private final CampusInformationMapper informations;
    private final InformationSourceMapper sources;
    private final TagMapper tags;
    private final InformationTagMapper informationTags;
    private final NotificationService notifications;
    private final InformationExtractor extractor;
    private final AiInformationExtractor aiExtractor;
    private final TodoTaskMapper tasks;
    private final CalendarEventMapper events;
    private final FileAttachmentMapper attachments;
    private final LocalFileService files;
    private final OcrService ocr;
    private final ObjectMapper json;

    public PageView<InformationView> list(String query, String status, String category, Boolean onlyUnread, long page, int size) {
        Long userId = UserContext.requireUserId();
        autoExpire(userId);
        long currentPage = Math.max(1, page);
        int pageSize = Math.min(100, Math.max(1, size));
        LambdaQueryWrapper<CampusInformation> wrapper = Wrappers.<CampusInformation>lambdaQuery()
                .eq(CampusInformation::getUserId, userId);
        if (status != null && !status.isBlank() && !"ALL".equals(status)) wrapper.eq(CampusInformation::getProcessStatus, status);
        if (category != null && !category.isBlank() && !"ALL".equals(category)) wrapper.eq(CampusInformation::getCategory, category);
        if (Boolean.TRUE.equals(onlyUnread)) wrapper.isNull(CampusInformation::getReadAt);
        if (query != null && !query.isBlank()) {
            String keyword = query.trim();
            wrapper.and(w -> w.like(CampusInformation::getTitle, keyword)
                    .or().like(CampusInformation::getSummary, keyword)
                    .or().like(CampusInformation::getPublisher, keyword)
                    .or().like(CampusInformation::getOriginalContent, keyword));
        }
        long total = informations.selectCount(wrapper);
        wrapper.orderByDesc(CampusInformation::getCreatedAt)
                .last("LIMIT " + pageSize + " OFFSET " + (currentPage - 1) * pageSize);
        return new PageView<>(views(informations.selectList(wrapper)), total, currentPage, pageSize);
    }

    public InformationView detail(Long id, boolean markRead) {
        CampusInformation info = requireOwned(id);
        if (markRead && info.getReadAt() == null) {
            info.setReadAt(LocalDateTime.now());
            informations.updateById(info);
            notifications.markBusinessRead("INFORMATION", info.getId());
        }
        return views(List.of(info)).getFirst();
    }

    @Transactional
    public InformationView createFromText(InformationCreateRequest request) {
        if ((request.content() == null || request.content().isBlank())
                && (request.title() == null || request.title().isBlank())) {
            throw new BusinessException("请粘贴通知内容或填写标题");
        }
        Long userId = UserContext.requireUserId();
        CampusInformation info = ingest(userId, null, "手动录入", request.title(), request.content(),
                request.originalUrl(), LocalDateTime.now(), null, request.category(), false, true);
        info.setReadAt(LocalDateTime.now());
        informations.updateById(info);
        return views(List.of(info)).getFirst();
    }

    @Transactional
    public InformationView createFromUpload(MultipartFile file) {
        FileAttachment attachment = files.save(file, "INFORMATION", null);
        String text = extractText(file, attachment);
        if (text.isBlank()) throw new BusinessException("未能从文件中提取到文字，请改为粘贴文本或检查 OCR 配置");
        Long userId = UserContext.requireUserId();
        CampusInformation info = ingest(userId, null, "本地文件", null, text, null,
                LocalDateTime.now(), attachment.getId(), null, false, true);
        info.setReadAt(LocalDateTime.now());
        informations.updateById(info);
        attachment.setBusinessId(info.getId());
        attachments.updateById(attachment);
        return views(List.of(info)).getFirst();
    }

    /**
     * 采集与手动录入共用的入库流程：规则抽取 + 可选 AI 覆盖 + 指纹去重 + 通知。
     */
    public CampusInformation ingest(Long userId, Long sourceId, String publisher, String title, String content,
                                    String originalUrl, LocalDateTime publishedAt, Long attachmentId,
                                    String overrideCategory, boolean notify, boolean throwOnDuplicate) {
        ExtractedInformation rule = extractor.extract(title, content, publisher, publishedAt);
        ExtractedInformation merged = rule;
        String aiRaw = null;
        BigDecimal confidence = rule.confidence();
        Optional<AiInformationExtractor.AiResult> ai = aiExtractor.extract(title, content);
        if (ai.isPresent()) {
            ExtractedInformation value = ai.get().info();
            merged = new ExtractedInformation(
                    firstNonBlank(value.title(), rule.title()),
                    firstNonBlank(value.publisher(), publisher),
                    firstNonBlank(value.category(), rule.category()),
                    firstNonNull(value.activityStartAt(), rule.activityStartAt()),
                    firstNonNull(value.activityEndAt(), rule.activityEndAt()),
                    firstNonNull(value.deadlineAt(), rule.deadlineAt()),
                    firstNonBlank(value.location(), rule.location()),
                    firstNonBlank(value.targetAudience(), rule.targetAudience()),
                    firstNonBlank(value.materialRequirements(), rule.materialRequirements()),
                    firstNonBlank(value.summary(), rule.summary()),
                    value.confidence() == null ? rule.confidence() : value.confidence(),
                    rule.evidence());
            aiRaw = ai.get().rawJson();
            confidence = merged.confidence();
        }
        String finalTitle = overrideTitle(title, merged.title());
        String fingerprint = fingerprint(finalTitle, originalUrl);
        Long duplicates = informations.selectCount(Wrappers.<CampusInformation>lambdaQuery()
                .eq(CampusInformation::getUserId, userId)
                .eq(CampusInformation::getFingerprint, fingerprint));
        if (duplicates > 0) {
            if (throwOnDuplicate) throw new BusinessException("已存在同标题的信息，请先在收件箱中找到它");
            return null;
        }
        // —— 相似度去重（标题/摘要 的 token 集合 Jaccard > 0.7 视为相似） ——
        List<CampusInformation> recent = informations.selectList(Wrappers.<CampusInformation>lambdaQuery()
                .eq(CampusInformation::getUserId, userId)
                .ge(CampusInformation::getCreatedAt, LocalDateTime.now().minusDays(30))
                .last("LIMIT 50"));
        List<Long> similarIds = new ArrayList<>();
        if (!recent.isEmpty()) {
            Set<String> newTokens = tokens(finalTitle, merged.summary(), content);
            for (CampusInformation old : recent) {
                Set<String> oldTokens = tokens(old.getTitle(), old.getSummary(), old.getOriginalContent());
                double sim = jaccard(newTokens, oldTokens);
                if (sim >= 0.70) similarIds.add(old.getId());
            }
        }
        CampusInformation info = new CampusInformation();
        info.setUserId(userId);
        info.setSourceId(sourceId);
        info.setTitle(finalTitle);
        info.setCategory(nonBlank(overrideCategory) ? overrideCategory : merged.category());
        info.setOriginalContent(content);
        info.setOriginalUrl(originalUrl);
        info.setAttachmentId(attachmentId);
        info.setFingerprint(fingerprint);
        info.setPublisher(firstNonBlank(merged.publisher(), publisher));
        info.setLocation(merged.location());
        info.setTargetAudience(merged.targetAudience());
        info.setActivityStartAt(merged.activityStartAt());
        info.setActivityEndAt(merged.activityEndAt());
        info.setDeadlineAt(merged.deadlineAt());
        info.setDeadlineConfirmed(0);
        info.setSummary(merged.summary());
        info.setMaterialRequirements(merged.materialRequirements());
        info.setAiConfidence(confidence);
        info.setAiRawJson(aiRaw);
        info.setEvidenceJson(writeEvidence(merged.evidence()));
        info.setProcessStatus("PENDING");
        info.setCreatedAt(LocalDateTime.now());
        info.setUpdatedAt(info.getCreatedAt());
        informations.insert(info);
        // —— 自动标签（入库后立即打） ——
        try {
            List<String> autoTags = aiExtractor.extractTags(finalTitle, content, info.getCategory());
            for (String tagName : autoTags) addTagInternal(info.getId(), userId, tagName);
        } catch (Exception ignore) { /* 标签失败不阻塞入库 */ }
        if (notify) {
            notifications.push(userId, "INFORMATION", "新信息：" + info.getTitle(), notificationBody(info),
                    "INFORMATION", info.getId());
        }
        return info;
    }

    @Transactional
    public InformationView update(Long id, InformationUpdateRequest request) {
        CampusInformation info = requireOwned(id);
        if (nonBlank(request.title())) info.setTitle(request.title().trim());
        if (nonBlank(request.category())) info.setCategory(request.category());
        if (nonBlank(request.publisher())) info.setPublisher(request.publisher());
        if (nonBlank(request.location())) info.setLocation(request.location());
        if (nonBlank(request.targetAudience())) info.setTargetAudience(request.targetAudience());
        if (nonBlank(request.materialRequirements())) info.setMaterialRequirements(request.materialRequirements());
        if (nonBlank(request.summary())) info.setSummary(request.summary());
        if (request.activityStartAt() != null) info.setActivityStartAt(request.activityStartAt());
        if (request.activityEndAt() != null) info.setActivityEndAt(request.activityEndAt());
        if (request.deadlineAt() != null) {
            info.setDeadlineAt(request.deadlineAt());
            info.setDeadlineConfirmed(request.deadlineConfirmed() != null && request.deadlineConfirmed() == 1 ? 1 : 0);
        } else if (request.deadlineConfirmed() != null) {
            info.setDeadlineConfirmed(request.deadlineConfirmed());
        }
        if (nonBlank(request.processStatus())) info.setProcessStatus(requireStatus(request.processStatus()));
        informations.updateById(info);
        return views(List.of(info)).getFirst();
    }

    @Transactional
    public InformationView updateStatus(Long id, String status) {
        CampusInformation info = requireOwned(id);
        info.setProcessStatus(requireStatus(status));
        if (info.getReadAt() == null) info.setReadAt(LocalDateTime.now());
        informations.updateById(info);
        return views(List.of(info)).getFirst();
    }

    public void delete(Long id) {
        CampusInformation info = requireOwned(id);
        informations.update(null, Wrappers.<CampusInformation>lambdaUpdate()
                .eq(CampusInformation::getId, id).set(CampusInformation::getFingerprint, null));
        informations.deleteById(info.getId());
    }

    public Map<String, Object> stats() {
        Long userId = UserContext.requireUserId();
        autoExpire(userId);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        List<String> excluded = List.of("DONE", "ARCHIVED", "EXPIRED");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("pending", informations.selectCount(Wrappers.<CampusInformation>lambdaQuery()
                .eq(CampusInformation::getUserId, userId).eq(CampusInformation::getProcessStatus, "PENDING")));
        out.put("unread", informations.selectCount(Wrappers.<CampusInformation>lambdaQuery()
                .eq(CampusInformation::getUserId, userId).isNull(CampusInformation::getReadAt)));
        out.put("todayNew", informations.selectCount(Wrappers.<CampusInformation>lambdaQuery()
                .eq(CampusInformation::getUserId, userId).ge(CampusInformation::getCreatedAt, todayStart)));
        out.put("dueSoon", informations.selectCount(Wrappers.<CampusInformation>lambdaQuery()
                .eq(CampusInformation::getUserId, userId)
                .between(CampusInformation::getDeadlineAt, now, now.plusDays(3))
                .notIn(CampusInformation::getProcessStatus, excluded)));
        out.put("deadlines", informations.selectList(Wrappers.<CampusInformation>lambdaQuery()
                .select(CampusInformation::getId, CampusInformation::getTitle, CampusInformation::getPublisher,
                        CampusInformation::getDeadlineAt, CampusInformation::getDeadlineConfirmed,
                        CampusInformation::getProcessStatus)
                .eq(CampusInformation::getUserId, userId)
                .isNotNull(CampusInformation::getDeadlineAt)
                .between(CampusInformation::getDeadlineAt, now.minusDays(1), now.plusDays(3))
                .notIn(CampusInformation::getProcessStatus, excluded)
                .orderByAsc(CampusInformation::getDeadlineAt)
                .last("LIMIT 12")));
        out.put("notificationUnread", notifications.unreadCount());
        return out;
    }

    @Transactional
    public Map<String, Object> convert(Long id, String target) {
        CampusInformation info = requireOwned(id);
        String kind = target == null ? "" : target.toUpperCase(Locale.ROOT);
        if ("TODO".equals(kind)) {
            TodoTask existing = tasks.selectOne(Wrappers.<TodoTask>lambdaQuery()
                    .eq(TodoTask::getUserId, info.getUserId())
                    .eq(TodoTask::getSourceType, "INFORMATION")
                    .eq(TodoTask::getSourceId, id).last("LIMIT 1"));
            if (existing != null) return Map.of("kind", "TODO", "id", existing.getId(), "existing", true);
            TodoTask task = new TodoTask();
            task.setUserId(info.getUserId());
            task.setTitle(info.getTitle());
            task.setDescription(info.getSummary());
            task.setPriority(priority(info.getDeadlineAt()));
            task.setStatus("TODO");
            task.setDueAt(firstNonNull(info.getDeadlineAt(), info.getActivityStartAt()));
            task.setSourceType("INFORMATION");
            task.setSourceId(id);
            tasks.insert(task);
            markRegistered(info);
            return Map.of("kind", "TODO", "id", task.getId(), "existing", false);
        }
        if ("CALENDAR".equals(kind)) {
            LocalDateTime start = firstNonNull(info.getActivityStartAt(), info.getDeadlineAt());
            if (start == null) throw new BusinessException("该信息没有可用时间，请先补全活动时间或截止时间");
            CalendarEvent existing = events.selectOne(Wrappers.<CalendarEvent>lambdaQuery()
                    .eq(CalendarEvent::getUserId, info.getUserId())
                    .eq(CalendarEvent::getSourceType, "INFORMATION")
                    .eq(CalendarEvent::getSourceId, id).last("LIMIT 1"));
            if (existing != null) return Map.of("kind", "CALENDAR", "id", existing.getId(), "existing", true);
            CalendarEvent event = new CalendarEvent();
            event.setUserId(info.getUserId());
            event.setTitle(info.getTitle());
            event.setEventType("INFORMATION");
            event.setStartAt(start);
            event.setEndAt(info.getActivityEndAt() == null ? start.plusHours(1) : info.getActivityEndAt());
            event.setLocation(info.getLocation());
            event.setSourceType("INFORMATION");
            event.setSourceId(id);
            event.setConfirmed(1);
            events.insert(event);
            markRegistered(info);
            return Map.of("kind", "CALENDAR", "id", event.getId(), "existing", false);
        }
        throw new BusinessException("仅支持转待办（TODO）或加入日程（CALENDAR）");
    }

    public void addTag(Long informationId, String name) {
        CampusInformation info = requireOwned(informationId);
        if (!nonBlank(name)) throw new BusinessException("标签名称不能为空");
        Tag tag = tags.selectOne(Wrappers.<Tag>lambdaQuery()
                .eq(Tag::getUserId, info.getUserId()).eq(Tag::getName, name.trim()).last("LIMIT 1"));
        if (tag == null) {
            tag = new Tag();
            tag.setUserId(info.getUserId());
            tag.setName(name.trim());
            tag.setColor("#1769e0");
            tags.insert(tag);
        }
        informationTags.link(informationId, tag.getId());
    }

    public void removeTag(Long informationId, String name) {
        CampusInformation info = requireOwned(informationId);
        Tag tag = tags.selectOne(Wrappers.<Tag>lambdaQuery()
                .eq(Tag::getUserId, info.getUserId()).eq(Tag::getName, name.trim()).last("LIMIT 1"));
        if (tag != null) informationTags.unlink(informationId, tag.getId());
    }

    public List<InformationSource> sources() {
        Long userId = UserContext.requireUserId();
        List<InformationSource> list = sources.selectList(Wrappers.<InformationSource>lambdaQuery()
                .eq(InformationSource::getUserId, userId).orderByAsc(InformationSource::getId));
        if (list.isEmpty()) {
            InformationSource source = new InformationSource();
            source.setUserId(userId);
            source.setName("软件学院通知公告");
            source.setSourceType("WEB");
            source.setSourceUrl("https://www.sc.sdu.edu.cn/tzgg.htm");
            source.setEncoding("GB18030");
            source.setEnabled(1);
            source.setFetchIntervalMinutes(360);
            sources.insert(source);
            list = List.of(source);
        }
        return list;
    }

    public InformationSource addSource(SourceRequest request) {
        if (!nonBlank(request.name()) || !nonBlank(request.sourceUrl())) throw new BusinessException("请填写来源名称和网址");
        String url = request.sourceUrl().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) throw new BusinessException("网址需以 http:// 或 https:// 开头");
        InformationSource source = new InformationSource();
        source.setUserId(UserContext.requireUserId());
        source.setName(request.name().trim());
        source.setSourceType("WEB");
        source.setSourceUrl(url);
        source.setEncoding(nonBlank(request.encoding()) ? request.encoding().trim() : "UTF-8");
        source.setEnabled(1);
        source.setFetchIntervalMinutes(360);
        sources.insert(source);
        return source;
    }

    public InformationSource setSourceEnabled(Long id, boolean enabled) {
        InformationSource source = requireSource(id);
        source.setEnabled(enabled ? 1 : 0);
        sources.updateById(source);
        return source;
    }

    private void markRegistered(CampusInformation info) {
        info.setProcessStatus("REGISTERED");
        if (info.getReadAt() == null) info.setReadAt(LocalDateTime.now());
        informations.updateById(info);
    }

    private String priority(LocalDateTime deadline) {
        if (deadline == null) return "MEDIUM";
        LocalDateTime now = LocalDateTime.now();
        if (deadline.isBefore(now.plusDays(2))) return "HIGH";
        return "MEDIUM";
    }

    /** 证据序列化：空证据返回 null，不写 JSON 列 */
    private String writeEvidence(Map<String, String> evidence) {
        if (evidence == null || evidence.isEmpty()) return null;
        try {
            return json.writeValueAsString(evidence);
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, String> readEvidence(String evidenceJson) {
        if (evidenceJson == null || evidenceJson.isBlank()) return Map.of();
        try {
            return json.readValue(evidenceJson, new TypeReference<Map<String, String>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String notificationBody(CampusInformation info) {
        StringBuilder body = new StringBuilder();
        if (nonBlank(info.getPublisher())) body.append(info.getPublisher());
        if (info.getDeadlineAt() != null) {
            if (!body.isEmpty()) body.append(" · ");
            body.append("截止 ").append(info.getDeadlineAt().toLocalDate());
        }
        if (nonBlank(info.getSummary())) {
            if (!body.isEmpty()) body.append("\n");
            body.append(info.getSummary());
        }
        return body.toString();
    }

    private String extractText(MultipartFile file, FileAttachment attachment) {
        String name = attachment.getOriginalName().toLowerCase(Locale.ROOT);
        try {
            if (name.endsWith(".pdf")) {
                try (PDDocument document = Loader.loadPDF(file.getBytes())) {
                    return new PDFTextStripper().getText(document).trim();
                }
            }
            if (name.matches(".*\\.(png|jpg|jpeg|webp|bmp)$")) {
                if (!ocr.configured()) throw new BusinessException("本地 OCR 尚未配置，请改为粘贴文本");
                return ocr.recognize(Path.of(attachment.getStoragePath()));
            }
            if (name.endsWith(".txt") || name.endsWith(".md")) {
                return Files.readString(Path.of(attachment.getStoragePath()), StandardCharsets.UTF_8);
            }
            throw new BusinessException("仅支持 PDF、图片、TXT 或 Markdown；其他格式请粘贴文本");
        } catch (IOException e) {
            throw new BusinessException("文件读取失败：" + e.getMessage());
        }
    }

    private List<InformationView> views(List<CampusInformation> rows) {
        if (rows.isEmpty()) return List.of();
        List<Long> ids = rows.stream().map(CampusInformation::getId).toList();
        Map<Long, List<String>> tagMap = informationTags.namesByInformationIds(ids).stream()
                .collect(Collectors.groupingBy(InformationTagView::getInformationId,
                        Collectors.mapping(InformationTagView::getName, Collectors.toList())));
        Set<Long> sourceIds = rows.stream().map(CampusInformation::getSourceId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> sourceNames = sourceIds.isEmpty() ? Map.of()
                : sources.selectBatchIds(sourceIds).stream().collect(Collectors.toMap(InformationSource::getId, InformationSource::getName));
        return rows.stream().map(info -> new InformationView(
                info.getId(), info.getTitle(), info.getCategory(), info.getPublisher(), info.getOriginalUrl(),
                info.getActivityStartAt(), info.getActivityEndAt(), info.getDeadlineAt(),
                info.getDeadlineConfirmed(), info.getLocation(), info.getTargetAudience(),
                info.getMaterialRequirements(), info.getSummary(), info.getOriginalContent(),
                info.getProcessStatus(), info.getReadAt(), info.getCreatedAt(),
                tagMap.getOrDefault(info.getId(), List.of()), info.getAiConfidence(),
                info.getSourceId() == null ? null : sourceNames.get(info.getSourceId()),
                info.getAttachmentId(), info.getReadAt() == null,
                readEvidence(info.getEvidenceJson()))).toList();
    }

    private CampusInformation requireOwned(Long id) {
        CampusInformation info = informations.selectById(id);
        if (info == null || !UserContext.requireUserId().equals(info.getUserId())) throw new BusinessException("信息不存在或无权访问");
        return info;
    }

    private InformationSource requireSource(Long id) {
        InformationSource source = sources.selectById(id);
        if (source == null || !UserContext.requireUserId().equals(source.getUserId())) throw new BusinessException("信息来源不存在");
        return source;
    }

    private String requireStatus(String status) {
        String value = status == null ? "" : status.toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(value)) throw new BusinessException("不支持的处理状态");
        return value;
    }

    /**
     * 将所有"活跃态 + 截止时间已过"的信息自动转为 EXPIRED，并设为已读。
     * 这样过期信息不会继续出现在"待处理"和"未读"里，用户也不会被垃圾信息打扰。
     */
    private void autoExpire(Long userId) {
        LocalDateTime now = LocalDateTime.now();
        informations.update(null, Wrappers.<CampusInformation>lambdaUpdate()
                .eq(CampusInformation::getUserId, userId)
                .in(CampusInformation::getProcessStatus, ACTIVE_STATUSES)
                .isNotNull(CampusInformation::getDeadlineAt)
                .lt(CampusInformation::getDeadlineAt, now)
                .set(CampusInformation::getProcessStatus, "EXPIRED")
                .set(CampusInformation::getReadAt, now));
    }

    private String fingerprint(String title, String url) {
        String base = InformationExtractor.normalizeForFingerprint(title);
        if (base.isBlank()) base = url == null ? UUID.randomUUID().toString() : url;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(base.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte b : digest) builder.append(String.format("%02x", b));
            return builder.toString();
        } catch (Exception e) {
            return String.valueOf(base.hashCode());
        }
    }

    private String overrideTitle(String title, String extracted) {
        return nonBlank(title) ? title.trim() : extracted;
    }

    private boolean nonBlank(String value) {
        return value != null && !value.isBlank();
    }

    private String firstNonBlank(String a, String b) {
        return nonBlank(a) ? a : b;
    }

    private <T> T firstNonNull(T a, T b) {
        return a != null ? a : b;
    }

    public String aiStatus() {
        return aiExtractor.configured() ? "AI 抽取已配置，结果仍需人工确认" : "未配置 AI，使用规则抽取";
    }

    // ========== 自动标签 & 相似度去重辅助 ==========

    /** 内部加标签：不走用户鉴权（因为是 ingest 内部调用，userId 已确定） */
    private void addTagInternal(Long informationId, Long userId, String name) {
        if (name == null || name.isBlank()) return;
        Tag tag = tags.selectOne(Wrappers.<Tag>lambdaQuery()
                .eq(Tag::getUserId, userId).eq(Tag::getName, name.trim()).last("LIMIT 1"));
        if (tag == null) {
            tag = new Tag();
            tag.setUserId(userId);
            tag.setName(name.trim());
            tag.setColor("#1769e0");
            tags.insert(tag);
        }
        informationTags.link(informationId, tag.getId());
    }

    /** 从标题 + 摘要 + 正文提取规范化 token 集合（2-gram 单字 + 英文词）。 */
    private Set<String> tokens(String title, String summary, String content) {
        String merged = (title == null ? "" : title) + " "
                + (summary == null ? "" : summary) + " "
                + (content == null ? "" : content);
        // 截断正文避免超长
        if (merged.length() > 4000) merged = merged.substring(0, 4000);
        Set<String> tokens = new HashSet<>();
        // 中文 2-gram
        String chinese = merged.replaceAll("[^\\u4e00-\\u9fff]", "");
        for (int i = 0; i < chinese.length() - 1; i++) {
            tokens.add(chinese.substring(i, i + 2));
        }
        // 英文/数字词（2+ 字符）
        for (String word : merged.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (word.length() >= 2) tokens.add(word);
        }
        return tokens;
    }

    /** Jaccard 相似度：|A∩B| / |A∪B|。任一集合为空返回 0。 */
    private double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        Set<String> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        if (union.isEmpty()) return 0.0;
        return (double) intersection.size() / union.size();
    }
}
