package cn.edu.sdu.assistant.knowledge.service;

import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.course.entity.Course;
import cn.edu.sdu.assistant.course.mapper.CourseMapper;
import cn.edu.sdu.assistant.file.entity.FileAttachment;
import cn.edu.sdu.assistant.file.mapper.FileAttachmentMapper;
import cn.edu.sdu.assistant.file.service.LocalFileService;
import cn.edu.sdu.assistant.importer.service.OcrService;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeAnswerSource;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeAskResult;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeDocumentView;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeNoteRequest;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeSearchRow;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeUpdateRequest;
import cn.edu.sdu.assistant.knowledge.dto.SharedKnowledgeView;
import cn.edu.sdu.assistant.knowledge.entity.KnowledgeDocument;
import cn.edu.sdu.assistant.knowledge.entity.KnowledgeShare;
import cn.edu.sdu.assistant.knowledge.mapper.KnowledgeDocumentMapper;
import cn.edu.sdu.assistant.knowledge.mapper.KnowledgeShareMapper;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 知识库服务：文件/笔记入库、元数据管理、ngram 全文检索、检索式问答（来源追溯）。
 * 正确性约定：正文提取失败如实标记 FAILED（可重试），不支持的类型如实标记 ARCHIVED_ONLY，
 * 问答只返回真实命中的片段，绝不编造内容。
 */
@Service
@RequiredArgsConstructor
public class KnowledgeService {

    private static final int DETAIL_PREVIEW_LENGTH = 2000;
    private static final int SNIPPET_LENGTH = 220;
    private static final int ASK_SOURCE_LIMIT = 5;
    private static final int EXPORT_LIMIT = 5000;
    /** 分享可见的正文片段长度 */
    private static final int SHARED_SNIPPET_LENGTH = 600;
    private static final DateTimeFormatter EXPORT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final KnowledgeDocumentMapper documents;
    private final KnowledgeShareMapper shares;
    private final LocalFileService files;
    private final FileAttachmentMapper attachments;
    private final CourseMapper courses;
    private final UserMapper users;
    private final OcrService ocr;

    // ---------- 入库 ----------

    @Transactional
    public KnowledgeDocumentView upload(MultipartFile file, Long courseId, String semester, String projectName,
                                        String keywords, String summary, String title) {
        FileAttachment attachment = files.save(file, "KNOWLEDGE", null);
        String name = attachment.getOriginalName();
        KnowledgeDocument doc = new KnowledgeDocument();
        doc.setUserId(UserContext.requireUserId());
        doc.setAttachmentId(attachment.getId());
        doc.setDocType("FILE");
        doc.setTitle(title == null || title.isBlank() ? KnowledgeSnippets.titleFromFileName(name) : title.trim());
        applyMeta(doc, new KnowledgeUpdateRequest(null, courseId, semester, projectName, keywords, summary));
        IndexResult result = extract(Path.of(attachment.getStoragePath()), name);
        doc.setContentText(result.text());
        doc.setIndexStatus(result.status());
        documents.insert(doc);
        attachment.setBusinessId(doc.getId());
        attachments.updateById(attachment);
        return views(List.of(documents.selectById(doc.getId())), Map.of()).getFirst();
    }

    @Transactional
    public KnowledgeDocumentView createNote(KnowledgeNoteRequest request) {
        if (request.content() == null || request.content().isBlank()) {
            throw new BusinessException("请输入笔记内容");
        }
        String title = request.title() == null || request.title().isBlank() ? "未命名笔记" : request.title().trim();
        FileAttachment attachment = files.saveText(title + ".md", request.content(), "KNOWLEDGE", null);
        KnowledgeDocument doc = new KnowledgeDocument();
        doc.setUserId(UserContext.requireUserId());
        doc.setAttachmentId(attachment.getId());
        doc.setDocType("NOTE");
        doc.setTitle(title);
        applyMeta(doc, new KnowledgeUpdateRequest(null, request.courseId(), request.semester(),
                request.projectName(), request.keywords(), request.summary()));
        doc.setContentText(request.content());
        doc.setIndexStatus("INDEXED");
        documents.insert(doc);
        attachment.setBusinessId(doc.getId());
        attachments.updateById(attachment);
        return views(List.of(documents.selectById(doc.getId())), Map.of()).getFirst();
    }

    // ---------- 查询 ----------

    public Map<String, Object> list(String query, Long courseId, String semester, String docType, String indexStatus, int page, int size) {
        Long userId = UserContext.requireUserId();
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, size));
        String sanitized = KnowledgeSnippets.sanitizeBooleanQuery(query);
        String effectiveQuery = query == null || query.isBlank() ? null : sanitized;
        List<KnowledgeSearchRow> rows = documents.search(userId, effectiveQuery, courseId,
                blankToNull(semester), blankToNull(docType), blankToNull(indexStatus), (safePage - 1) * safeSize, safeSize);
        long total = documents.countSearch(userId, effectiveQuery, courseId, blankToNull(semester),
                blankToNull(docType), blankToNull(indexStatus));
        boolean searching = effectiveQuery != null;
        List<KnowledgeDocumentView> views = rows.stream()
                .map(row -> new KnowledgeDocumentView(row.getId(), row.getDocType(), row.getTitle(),
                        row.getAttachmentId(), null, row.getCourseId(), null, row.getSemester(), row.getProjectName(),
                        KnowledgeSnippets.parseKeywordsJson(row.getKeywords()), row.getSummary(),
                        searching ? KnowledgeSnippets.snippet(row.getContentText(), query, SNIPPET_LENGTH) : null,
                        row.getIndexStatus(), statusMessage(row.getIndexStatus()), null,
                        row.getCreatedAt(), row.getUpdatedAt()))
                .toList();
        return Map.of("records", withCourseNames(views), "total", total, "page", safePage, "size", safeSize);
    }

    public KnowledgeDocumentView detail(Long id) {
        KnowledgeDocument doc = requireOwned(id);
        Map<Long, String> courseNames = doc.getCourseId() == null ? Map.of()
                : courseNames(List.of(doc.getCourseId()));
        KnowledgeDocumentView base = views(List.of(doc), courseNames).getFirst();
        String preview = doc.getContentText() == null ? null
                : KnowledgeSnippets.snippet(doc.getContentText(), null, DETAIL_PREVIEW_LENGTH);
        return new KnowledgeDocumentView(base.id(), base.docType(), base.title(), base.attachmentId(),
                files.requireOwned(doc.getAttachmentId()).getOriginalName(), base.courseId(), base.courseName(),
                base.semester(), base.projectName(), base.keywords(), base.summary(), null,
                base.indexStatus(), base.statusMessage(), preview, base.createdAt(), base.updatedAt());
    }

    // ---------- 维护 ----------

    @Transactional
    public KnowledgeDocumentView update(Long id, KnowledgeUpdateRequest request) {
        KnowledgeDocument doc = requireOwned(id);
        applyMeta(doc, request);
        doc.setUpdatedAt(LocalDateTime.now());
        documents.updateById(doc);
        return views(List.of(doc), doc.getCourseId() == null ? Map.of() : courseNames(List.of(doc.getCourseId())))
                .getFirst();
    }

    @Transactional
    public void delete(Long id) {
        documents.deleteById(requireOwned(id).getId());
    }

    @Transactional
    public KnowledgeDocumentView reindex(Long id) {
        KnowledgeDocument doc = requireOwned(id);
        if (!"FILE".equals(doc.getDocType())) throw new BusinessException("文本笔记无需重建索引");
        FileAttachment attachment = files.requireOwned(doc.getAttachmentId());
        IndexResult result = extract(Path.of(attachment.getStoragePath()), attachment.getOriginalName());
        doc.setContentText(result.text());
        doc.setIndexStatus(result.status());
        doc.setUpdatedAt(LocalDateTime.now());
        documents.updateById(doc);
        return views(List.of(doc), doc.getCourseId() == null ? Map.of() : courseNames(List.of(doc.getCourseId())))
                .getFirst();
    }

    // ---------- 检索式问答（来源追溯，不生成内容） ----------

    public KnowledgeAskResult ask(String question) {
        Long userId = UserContext.requireUserId();
        String sanitized = KnowledgeSnippets.sanitizeBooleanQuery(question);
        if (sanitized.isBlank()) throw new BusinessException("请输入有效的问题");
        // 先整句搜索（content_text LIKE 兜底保证无标点中文也能命中），未命中时按多词组扩展逐项检索并合并去重。
        List<KnowledgeSearchRow> rows = documents.search(userId, sanitized, null, null, null, null, 0, ASK_SOURCE_LIMIT);
        String hitQuery = sanitized;
        if (rows.isEmpty()) {
            java.util.LinkedHashMap<Long, KnowledgeSearchRow> merged = new java.util.LinkedHashMap<>();
            for (String term : KnowledgeSnippets.expandQuestionTerms(question)) {
                List<KnowledgeSearchRow> found = documents.search(userId, term, null, null, null, null, 0, ASK_SOURCE_LIMIT);
                if (found.isEmpty()) continue;
                for (KnowledgeSearchRow row : found) merged.putIfAbsent(row.getId(), row);
                hitQuery = term;
                if (merged.size() >= ASK_SOURCE_LIMIT) break;
            }
            rows = new java.util.ArrayList<>(merged.values());
        }
        if (rows.isEmpty()) {
            return new KnowledgeAskResult(question, false,
                    "未在知识库中找到与该问题相关的资料。可先在「添加资料」上传课件或笔记后再试。", List.of());
        }
        final String finalHitQuery = hitQuery;
        List<Long> attachmentIds = rows.stream().map(KnowledgeSearchRow::getAttachmentId).filter(Objects::nonNull).toList();
        Map<Long, String> fileNames = attachmentIds.isEmpty() ? Map.of()
                : attachments.selectBatchIds(attachmentIds).stream()
                        .collect(Collectors.toMap(FileAttachment::getId, FileAttachment::getOriginalName, (a, b) -> a));
        List<KnowledgeAnswerSource> sources = rows.stream()
                .map(row -> new KnowledgeAnswerSource(row.getId(), row.getTitle(),
                        KnowledgeSnippets.snippet(
                                row.getContentText() == null ? row.getSummary() : row.getContentText(),
                                finalHitQuery, SNIPPET_LENGTH),
                        row.getAttachmentId(), row.getAttachmentId() == null ? null : fileNames.get(row.getAttachmentId()),
                        row.getIndexStatus()))
                .toList();
        return new KnowledgeAskResult(question, true,
                "以下内容摘自你的知识库，共 " + sources.size() + " 条来源，可下载附件核对原文。", sources);
    }

    // ---------- 资料分享 ----------

    /** 生成或返回当前有效的分享码（每条文档至多一个有效分享，重复点分享幂等返回同一码） */
    @Transactional
    public Map<String, Object> share(Long id) {
        KnowledgeDocument doc = requireOwned(id);
        KnowledgeShare existing = activeShare(id);
        if (existing != null) {
            return Map.of("code", existing.getShareCode(), "createdAt", existing.getCreatedAt());
        }
        KnowledgeShare share = new KnowledgeShare();
        share.setDocId(id);
        share.setOwnerId(doc.getUserId());
        share.setShareCode(generateShareCode());
        share.setCreatedAt(LocalDateTime.now());
        shares.insert(share);
        return Map.of("code", share.getShareCode(), "createdAt", share.getCreatedAt());
    }

    /** 撤销分享码；未分享或已撤销时幂等返回 */
    @Transactional
    public void revokeShare(Long id) {
        requireOwned(id);
        KnowledgeShare share = activeShare(id);
        if (share != null) {
            share.setRevokedAt(LocalDateTime.now());
            shares.updateById(share);
        }
    }

    /** 凭分享码查看资料摘要与要点片段（免登录只读，不含正文全文与附件下载） */
    public SharedKnowledgeView sharedView(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        KnowledgeShare share = shares.selectOne(Wrappers.<KnowledgeShare>lambdaQuery()
                .eq(KnowledgeShare::getShareCode, normalized)
                .isNull(KnowledgeShare::getRevokedAt)
                .last("LIMIT 1"));
        if (share == null) throw new BusinessException("分享码无效或已撤销");
        KnowledgeDocument doc = documents.selectById(share.getDocId());
        if (doc == null) throw new BusinessException("分享的资料已被删除");
        User owner = users.selectById(doc.getUserId());
        String ownerName = owner == null || owner.getDisplayName() == null ? "" : owner.getDisplayName();
        return new SharedKnowledgeView(doc.getTitle(),
                "NOTE".equals(doc.getDocType()) ? "笔记" : "文件",
                doc.getSummary(),
                KnowledgeSnippets.parseKeywordsJson(doc.getKeywords()),
                doc.getContentText() == null ? null : KnowledgeSnippets.snippet(doc.getContentText(), null, SHARED_SNIPPET_LENGTH),
                ownerName, doc.getCreatedAt());
    }

    private KnowledgeShare activeShare(Long docId) {
        return shares.selectOne(Wrappers.<KnowledgeShare>lambdaQuery()
                .eq(KnowledgeShare::getDocId, docId)
                .isNull(KnowledgeShare::getRevokedAt)
                .last("LIMIT 1"));
    }

    /** 8 位分享码，去掉易混淆的 I/O/0/1 等字符 */
    private String generateShareCode() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        SecureRandom random = new SecureRandom();
        StringBuilder builder = new StringBuilder(8);
        for (int i = 0; i < 8; i++) builder.append(alphabet.charAt(random.nextInt(alphabet.length())));
        return builder.toString();
    }

    // ---------- 能力探测（OCR 引导） ----------

    /**
     * 返回本机内容识别能力与配置引导。只描述真实能力，不承诺未配置的功能。
     */
    public Map<String, Object> capabilities() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ocr", ocr.capability());
        out.put("supportedExtract", List.of("PDF（含文本层）", "TXT", "Markdown"));
        out.put("ocrNeededTypes", List.of("PNG", "JPG", "JPEG", "WEBP", "BMP"));
        out.put("archiveOnlyTypes", List.of("DOCX", "PPTX", "XLSX", "DOC", "PPT", "XLS"));
        out.put("ocrSetupSteps", List.of(
                "下载并安装 Tesseract OCR（Windows 安装包 tesseract-ocr-w64-setup.exe，官方 GitHub releases）",
                "安装时勾选中文简体语言包（chi_sim）；记下安装路径，默认例如 C:\\Program Files\\Tesseract-OCR\\tesseract.exe",
                "配置环境变量 TESSERACT_COMMAND 指向 tesseract.exe（或改 application.yml 的 app.ocr.command）",
                "语言可通过 TESSERACT_LANGUAGE 调整，默认 chi_sim+eng",
                "重启后端服务，回到知识库刷新本页，状态会变为「已启用」",
                "对之前提取失败的图片资料点「重建索引」，即可提取正文并进入全文检索"
        ));
        return out;
    }

    // ---------- Excel 导出 ----------

    /**
     * 按当前筛选条件导出知识库清单为 xlsx（最多 5000 条）。
     * 仅导出元数据与摘要，不导出正文全文，避免文件过大。
     */
    public byte[] exportExcel(String query, Long courseId, String semester, String docType, String indexStatus) {
        Long userId = UserContext.requireUserId();
        String sanitized = KnowledgeSnippets.sanitizeBooleanQuery(query);
        String effectiveQuery = query == null || query.isBlank() ? null : sanitized;
        List<KnowledgeSearchRow> rows = documents.search(userId, effectiveQuery, courseId, blankToNull(semester),
                blankToNull(docType), blankToNull(indexStatus), 0, EXPORT_LIMIT);
        Map<Long, String> courseNames = courseIdMap(rows);
        Map<Long, String> attachmentNames = attachmentNameMap(rows);

        String[] headers = {"序号", "标题", "类型", "关联课程", "学期", "项目/实验", "关键词", "摘要",
                "索引状态", "附件文件", "创建时间", "更新时间"};
        int[] widths = {8, 40, 10, 20, 14, 24, 30, 50, 12, 30, 18, 18};

        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("知识库资料");
            CellStyle headerStyle = headerStyle(workbook);
            CellStyle bodyStyle = bodyStyle(workbook);
            CellStyle wrapStyle = wrapStyle(workbook);

            Row headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(22);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, widths[i] * 256);
            }

            int rowIndex = 1;
            for (KnowledgeSearchRow row : rows) {
                Row sheetRow = sheet.createRow(rowIndex);
                sheetRow.setHeightInPoints(20);
                setCell(sheetRow, 0, String.valueOf(rowIndex), bodyStyle);
                setCell(sheetRow, 1, row.getTitle(), bodyStyle);
                setCell(sheetRow, 2, "NOTE".equals(row.getDocType()) ? "笔记" : "文件", bodyStyle);
                setCell(sheetRow, 3, row.getCourseId() == null ? "" : courseNames.getOrDefault(row.getCourseId(), ""), bodyStyle);
                setCell(sheetRow, 4, row.getSemester(), bodyStyle);
                setCell(sheetRow, 5, row.getProjectName(), bodyStyle);
                setCell(sheetRow, 6, String.join("、", KnowledgeSnippets.parseKeywordsJson(row.getKeywords())), wrapStyle);
                setCell(sheetRow, 7, row.getSummary(), wrapStyle);
                setCell(sheetRow, 8, statusLabel(row.getIndexStatus()), bodyStyle);
                setCell(sheetRow, 9, row.getAttachmentId() == null ? "" : attachmentNames.getOrDefault(row.getAttachmentId(), ""), bodyStyle);
                setCell(sheetRow, 10, row.getCreatedAt() == null ? "" : row.getCreatedAt().format(EXPORT_TIME), bodyStyle);
                setCell(sheetRow, 11, row.getUpdatedAt() == null ? "" : row.getUpdatedAt().format(EXPORT_TIME), bodyStyle);
                rowIndex++;
            }

            if (!rows.isEmpty()) {
                sheet.setAutoFilter(new CellRangeAddress(0, rowIndex - 1, 0, headers.length - 1));
            }
            sheet.createFreezePane(0, 1);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException("导出 Excel 失败：" + e.getMessage());
        }
    }

    private CellStyle headerStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        return style;
    }

    private CellStyle bodyStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        return style;
    }

    private CellStyle wrapStyle(XSSFWorkbook workbook) {
        CellStyle style = bodyStyle(workbook);
        style.setWrapText(true);
        return style;
    }

    private void setCell(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "INDEXED" -> "已索引";
            case "FAILED" -> "提取失败";
            case "ARCHIVED_ONLY" -> "仅存档";
            default -> "待处理";
        };
    }

    private Map<Long, String> courseIdMap(List<KnowledgeSearchRow> rows) {
        List<Long> ids = rows.stream().map(KnowledgeSearchRow::getCourseId).filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty() ? Map.of() : courseNames(ids);
    }

    private Map<Long, String> attachmentNameMap(List<KnowledgeSearchRow> rows) {
        List<Long> ids = rows.stream().map(KnowledgeSearchRow::getAttachmentId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        return attachments.selectBatchIds(ids).stream().collect(Collectors.toMap(
                FileAttachment::getId,
                a -> a.getOriginalName() == null ? "" : a.getOriginalName(),
                (a, b) -> a));
    }

    // ---------- 内部 ----------

    private record IndexResult(String text, String status) {
    }

    /**
     * 从已存储文件提取正文。只做真实提取并如实标记：
     * PDF/TXT/MD 提取成功为 INDEXED，提取不到文字为 FAILED（可配置 OCR 后重试），
     * 图片在 OCR 未配置时为 FAILED，其他类型为 ARCHIVED_ONLY（仅存档，可按标题/关键词检索）。
     */
    private IndexResult extract(Path path, String originalName) {
        String name = originalName.toLowerCase(Locale.ROOT);
        try {
            if (name.endsWith(".pdf")) {
                try (PDDocument document = Loader.loadPDF(Files.readAllBytes(path))) {
                    String text = new PDFTextStripper().getText(document).trim();
                    return text.isEmpty()
                            ? new IndexResult(null, "FAILED")
                            : new IndexResult(text, "INDEXED");
                }
            }
            if (name.endsWith(".txt") || name.endsWith(".md")) {
                String text = readText(path).trim();
                return text.isEmpty() ? new IndexResult(null, "FAILED") : new IndexResult(text, "INDEXED");
            }
            if (name.matches(".*\\.(png|jpg|jpeg|webp|bmp)$")) {
                if (!ocr.configured()) {
                    // OCR 未配置时如实标记 FAILED 并入库（前端会提示配置引导），配置后可重建索引补全
                    return new IndexResult(null, "FAILED");
                }
                String text = ocr.recognize(path).trim();
                return text.isEmpty() ? new IndexResult(null, "FAILED") : new IndexResult(text, "INDEXED");
            }
            return new IndexResult(null, "ARCHIVED_ONLY");
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException("文件读取失败：" + e.getMessage());
        } catch (Exception e) {
            throw new BusinessException("内容提取失败，可在配置修复后重试「重建索引」");
        }
    }

    /** 文本文件按 UTF-8 读取，失败时降级 GBK，仍失败如实报错（常见于 Windows 导出的 GBK 笔记）。 */
    private String readText(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (Exception e) {
            return new String(bytes, Charset.forName("GBK"));
        }
    }

    private void applyMeta(KnowledgeDocument doc, KnowledgeUpdateRequest request) {
        if (request.title() != null) {
            if (request.title().isBlank()) throw new BusinessException("标题不能为空");
            doc.setTitle(request.title().trim());
        }
        if (request.courseId() != null) {
            Course course = courses.selectById(request.courseId());
            if (course == null || !doc.getUserId().equals(course.getUserId())) {
                throw new BusinessException("课程不存在或无权关联");
            }
            doc.setCourseId(request.courseId());
            if (course.getSemester() != null && !course.getSemester().isBlank()
                    && (request.semester() == null || request.semester().isBlank())) {
                doc.setSemester(course.getSemester());
            }
        }
        if (request.semester() != null) doc.setSemester(request.semester().isBlank() ? null : request.semester().trim());
        if (request.projectName() != null) doc.setProjectName(request.projectName().isBlank() ? null : request.projectName().trim());
        if (request.keywords() != null) doc.setKeywords(KnowledgeSnippets.keywordsJson(KnowledgeSnippets.parseKeywords(request.keywords())));
        if (request.summary() != null) doc.setSummary(request.summary().isBlank() ? null : request.summary().trim());
    }

    private List<KnowledgeDocumentView> views(List<KnowledgeDocument> docs, Map<Long, String> courseNames) {
        List<Long> courseIds = docs.stream().map(KnowledgeDocument::getCourseId).filter(Objects::nonNull).toList();
        Map<Long, String> names = courseIds.isEmpty() ? courseNames : courseNames(courseIds);
        return docs.stream().map(doc -> new KnowledgeDocumentView(
                doc.getId(), doc.getDocType(), doc.getTitle(), doc.getAttachmentId(), null,
                doc.getCourseId(), doc.getCourseId() == null ? null : names.get(doc.getCourseId()),
                doc.getSemester(), doc.getProjectName(),
                KnowledgeSnippets.parseKeywordsJson(doc.getKeywords()), doc.getSummary(),
                null, doc.getIndexStatus(), statusMessage(doc.getIndexStatus()), null,
                doc.getCreatedAt(), doc.getUpdatedAt())).toList();
    }

    private List<KnowledgeDocumentView> withCourseNames(List<KnowledgeDocumentView> views) {
        Set<Long> ids = views.stream().map(KnowledgeDocumentView::courseId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) return views;
        Map<Long, String> names = courseNames(List.copyOf(ids));
        return views.stream().map(view -> new KnowledgeDocumentView(view.id(), view.docType(), view.title(),
                view.attachmentId(), view.originalName(), view.courseId(),
                view.courseId() == null ? null : names.get(view.courseId()),
                view.semester(), view.projectName(), view.keywords(), view.summary(), view.snippet(),
                view.indexStatus(), view.statusMessage(), view.preview(), view.createdAt(), view.updatedAt()))
                .toList();
    }

    private Map<Long, String> courseNames(List<Long> ids) {
        return courses.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Course::getId, Course::getCourseName, (a, b) -> a));
    }

    private KnowledgeDocument requireOwned(Long id) {
        KnowledgeDocument doc = documents.selectById(id);
        if (doc == null || !UserContext.requireUserId().equals(doc.getUserId())) {
            throw new BusinessException("文档不存在或无权访问");
        }
        return doc;
    }

    private String statusMessage(String status) {
        return switch (status == null ? "" : status) {
            case "INDEXED" -> "正文已建全文索引，可全文检索与问答引用";
            case "FAILED" -> "正文提取失败：扫描件或 OCR 未配置，可修复配置后重建索引";
            case "ARCHIVED_ONLY" -> "该类型仅存档，不支持内容提取，可按标题/关键词/摘要检索";
            default -> "待处理";
        };
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
