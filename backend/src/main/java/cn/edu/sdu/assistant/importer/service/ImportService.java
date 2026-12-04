package cn.edu.sdu.assistant.importer.service;

import cn.edu.sdu.assistant.academic.dto.GradeRequest;
import cn.edu.sdu.assistant.academic.entity.GradeRecord;
import cn.edu.sdu.assistant.academic.service.AcademicService;
import cn.edu.sdu.assistant.college.dto.StudentCollegeView;
import cn.edu.sdu.assistant.college.entity.College;
import cn.edu.sdu.assistant.college.mapper.CollegeMapper;
import cn.edu.sdu.assistant.college.service.CollegeService;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.course.entity.Course;
import cn.edu.sdu.assistant.course.entity.CourseSchedule;
import cn.edu.sdu.assistant.course.mapper.CourseMapper;
import cn.edu.sdu.assistant.course.mapper.CourseScheduleMapper;
import cn.edu.sdu.assistant.file.entity.FileAttachment;
import cn.edu.sdu.assistant.file.service.LocalFileService;
import cn.edu.sdu.assistant.importer.dto.CourseScheduleCandidate;
import cn.edu.sdu.assistant.importer.dto.GradeCandidate;
import cn.edu.sdu.assistant.importer.dto.ImportBatchView;
import cn.edu.sdu.assistant.importer.dto.StudentRosterCandidate;
import cn.edu.sdu.assistant.importer.entity.DataImportBatch;
import cn.edu.sdu.assistant.importer.entity.DataImportCandidate;
import cn.edu.sdu.assistant.importer.mapper.DataImportBatchMapper;
import cn.edu.sdu.assistant.importer.mapper.DataImportCandidateMapper;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service @RequiredArgsConstructor
public class ImportService {
    private final DataImportBatchMapper batches;
    private final DataImportCandidateMapper candidates;
    private final LocalFileService files;
    private final OcrService ocr;
    private final ObjectMapper json;
    private final CourseMapper courses;
    private final CourseScheduleMapper schedules;
    private final AcademicService academic;
    private final CollegeMapper colleges;
    private final CollegeService collegeService;
    private final UserMapper users;
    private final cn.edu.sdu.assistant.semester.mapper.SemesterMapper semesterMapper;

    public Map<String, Object> capabilities() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("excel", true);
        out.put("pdfText", true);
        out.put("imageUpload", true);
        out.put("ocr", ocr.capability());
        out.put("candidateTypes", List.of("COURSE_SCHEDULE", "LAB_SCHEDULE", "GRADE", "STUDENT_ROSTER", "TEXT"));
        out.put("adminOnlyTypes", List.of("STUDENT_ROSTER"));
        out.put("unsupportedTypes", Map.of("ASSESSMENT", "综测活动记录表"));
        return out;
    }

    @Transactional
    public ImportBatchView analyze(MultipartFile file, String importType) {
        Long uid = UserContext.requireUserId();
        FileAttachment attachment = files.save(file, "DATA_IMPORT", null);
        DataImportBatch batch = new DataImportBatch();
        batch.setUserId(uid);
        batch.setAttachmentId(attachment.getId());
        batch.setImportType(importType == null || importType.isBlank() ? "AUTO" : importType.trim().toUpperCase(Locale.ROOT));
        batch.setFileName(attachment.getOriginalName());
        batch.setStatus("ANALYZING");
        batch.setTotalRows(0);
        batch.setValidRows(0);
        batches.insert(batch);
        try {
            String name = attachment.getOriginalName().toLowerCase(Locale.ROOT);
            List<DataImportCandidate> rows = new ArrayList<>();
            if (name.endsWith(".xlsx") || name.endsWith(".xls")) {
                rows = parseWorkbook(file, batch);
            } else if (name.endsWith(".pdf")) {
                rows = parsePdf(file, batch);
            } else if (name.matches(".*\\.(png|jpg|jpeg|webp|bmp)$")) {
                rows = parseImage(attachment, batch);
            } else {
                throw new BusinessException("暂不支持该文件类型");
            }
            batch.setTotalRows(rows.size());
            batch.setValidRows((int) rows.stream().filter(r -> "PENDING".equals(r.getStatus())).count());
            if (!"OCR_NOT_CONFIGURED".equals(batch.getStatus()) && !"UNSUPPORTED_TYPE".equals(batch.getStatus())) {
                batch.setStatus("PENDING_CONFIRMATION");
            }
            batches.updateById(batch);
            return new ImportBatchView(batch, rows, capabilities());
        } catch (Exception e) {
            batch.setStatus("FAILED");
            batch.setErrorMessage(e.getMessage());
            batches.updateById(batch);
            if (e instanceof BusinessException b) throw b;
            throw new BusinessException("文件解析失败：" + e.getMessage());
        }
    }

    private List<DataImportCandidate> parseWorkbook(MultipartFile file, DataImportBatch batch) throws Exception {
        List<DataImportCandidate> out = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            DataFormatter formatter = new DataFormatter(Locale.CHINA);
            if ("STUDENT_ROSTER".equals(batch.getImportType())) {
                UserContext.requireAdmin();
                return parseRoster(workbook, batch, formatter);
            }
            List<ScheduleTableParser.SheetResult> results = new ArrayList<>();
            for (Sheet sheet : workbook) {
                ScheduleTableParser.SheetResult result = ScheduleTableParser.detect(sheet, formatter);
                if (result == null) result = GridScheduleParser.detect(sheet, formatter);
                if (result != null) results.add(result);
            }
            if (results.isEmpty()) {
                List<GradeTableParser.SheetResult> gradeResults = new ArrayList<>();
                for (Sheet sheet : workbook) {
                    GradeTableParser.SheetResult result = GradeTableParser.detect(sheet, formatter);
                    if (result != null) gradeResults.add(result);
                }
                if (!gradeResults.isEmpty()) {
                    batch.setDetectedType("GRADE");
                    for (GradeTableParser.SheetResult result : gradeResults) {
                        for (GradeTableParser.ParsedRow row : result.rows()) out.add(insert(batch, row));
                    }
                    return out;
                }
                List<StudentRosterParser.SheetResult> rosterResults = new ArrayList<>();
                for (Sheet sheet : workbook) {
                    StudentRosterParser.SheetResult result = StudentRosterParser.detect(sheet, formatter);
                    if (result != null) rosterResults.add(result);
                }
                if (!rosterResults.isEmpty()) {
                    UserContext.requireAdmin();
                    batch.setDetectedType("STUDENT_ROSTER");
                    for (StudentRosterParser.SheetResult result : rosterResults) {
                        for (StudentRosterParser.ParsedRow row : result.rows()) out.add(insertRoster(batch, row));
                    }
                    return out;
                }
                String unsupported = TableTypeDetector.detect(workbook, formatter);
                if (unsupported == null) {
                    throw new BusinessException("未识别到课表或成绩表结构。课表需表头包含“星期”和“课程/实验课程安排”，或为左侧节次、表头星期一到星期日的网格课表；成绩表需包含课程名称、学分与成绩或绩点列");
                }
                batch.setStatus("UNSUPPORTED_TYPE");
                batch.setDetectedType(unsupported);
                batch.setErrorMessage("ASSESSMENT".equals(unsupported)
                        ? "识别为综测活动记录表；综测导入将在综测模块中开放，本次未写入任何记录"
                        : "识别为成绩表，但未找到完整的课程名称、学分与成绩或绩点列；请检查表头后重新上传");
                batches.updateById(batch);
                return out;
            }
            // 表头自动识别优先；用户从「实验课」视图进入且自动判为普通课程时，按用户意图覆盖
            boolean detectedLab = results.stream().anyMatch(r -> "LAB_SCHEDULE".equals(r.tableType()));
            boolean asLab = labRequested(batch) || detectedLab;
            batch.setDetectedType(asLab ? "LAB_SCHEDULE" : "COURSE_SCHEDULE");
            for (ScheduleTableParser.SheetResult result : results) {
                for (ScheduleTableParser.ParsedRow row : result.rows()) {
                    if (asLab && !"LAB_SCHEDULE".equals(row.candidateType())) {
                        out.add(insert(batch, row.rowNo(), row.sheetName(), "LAB_SCHEDULE", row.raw(),
                                asLabClass(row.candidate()), row.status()));
                    } else {
                        out.add(insert(batch, row));
                    }
                }
            }
        }
        return out;
    }

    private List<DataImportCandidate> parsePdf(MultipartFile file, DataImportBatch batch) throws Exception {
        String text;
        try (PDDocument document = Loader.loadPDF(file.getBytes())) {
            text = new PDFTextStripper().getText(document).trim();
        }
        // PDF 课表：先尝试按文本行结构化为课程候选（与图片 OCR 文本共用同一解析器）；
        // 只有解析不出完整课程时才退回整段 TEXT 候选，避免生成无法确认的文本记录。
        if (List.of("AUTO", "COURSE_SCHEDULE", "LAB_SCHEDULE").contains(batch.getImportType())) {
            String semester = ImageScheduleTextParser.detectSemester(text, LocalDate.now());
            List<CourseScheduleCandidate> scheduleRows = ImageScheduleTextParser.tryParse(text, semester);
            if (!scheduleRows.isEmpty()) {
                // 用户从「实验课」视图进入时，PDF 解析出的记录按实验课写入
                boolean asLab = labRequested(batch);
                batch.setDetectedType(asLab ? "LAB_SCHEDULE" : "COURSE_SCHEDULE");
                List<DataImportCandidate> out = new ArrayList<>();
                int rowNo = 1;
                for (CourseScheduleCandidate candidate : scheduleRows) {
                    Map<String, Object> lineRaw = new LinkedHashMap<>();
                    lineRaw.put("text", candidate.rawText() == null ? "" : candidate.rawText());
                    out.add(insert(batch, rowNo++, "", asLab ? "LAB_SCHEDULE" : "COURSE_SCHEDULE", lineRaw, fixedCandidate(candidate, batch), "PENDING"));
                }
                return out;
            }
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("text", text);
        Map<String, Object> parsed = new LinkedHashMap<>(raw);
        parsed.put("sourceType", "PDF_TEXT");
        return List.of(insert(batch, 1, "PDF", "TEXT", raw, parsed, text.isBlank() ? "NEEDS_REVIEW" : "PENDING"));
    }

    private List<DataImportCandidate> parseImage(FileAttachment file, DataImportBatch batch) throws Exception {
        Map<String, Object> raw = Map.of("fileName", file.getOriginalName());
        if (!ocr.configured()) {
            batch.setStatus("OCR_NOT_CONFIGURED");
            Map<String, Object> parsed = new LinkedHashMap<>();
            parsed.put("text", "");
            parsed.put("sourceType", "IMAGE_OCR");
            parsed.put("ocrConfigured", false);
            return List.of(insert(batch, 1, "IMAGE", "TEXT", raw, parsed, "NEEDS_OCR"));
        }
        java.nio.file.Path imagePath = java.nio.file.Path.of(file.getStoragePath());
        // Windows OCR 同时返回词级坐标，网格课表可直接按列还原；Tesseract 只提供纯文本
        OcrLayout layout = ocr.layoutSupported() ? ocr.recognizeLayout(imagePath) : null;
        String text = layout != null ? layout.text() : ocr.recognize(imagePath);
        // 课表图片：优先按列还原表格，失败再尝试文本行结构化，最后回退整段文本
        if (List.of("AUTO", "COURSE_SCHEDULE", "LAB_SCHEDULE").contains(batch.getImportType())) {
            String semester = ImageScheduleTextParser.detectSemester(text, LocalDate.now());
            List<CourseScheduleCandidate> scheduleRows = List.of();
            if (layout != null) {
                try {
                    scheduleRows = ImageGridScheduleParser.tryParse(layout, semester);
                } catch (RuntimeException ignored) {
                    scheduleRows = List.of();
                }
            }
            if (scheduleRows.isEmpty()) scheduleRows = ImageScheduleTextParser.tryParse(text, semester);
            if (!scheduleRows.isEmpty()) {
                // 用户从「实验课」视图进入导入时，把图片解析出的记录一律标为实验课
                boolean asLab = "LAB_SCHEDULE".equals(batch.getImportType());
                batch.setDetectedType(asLab ? "LAB_SCHEDULE" : "COURSE_SCHEDULE");
                List<DataImportCandidate> out = new ArrayList<>();
                int rowNo = 1;
                for (CourseScheduleCandidate candidate : scheduleRows) {
                    CourseScheduleCandidate fixed = asLab ? asLabClass(candidate) : candidate;
                    Map<String, Object> lineRaw = Map.of("fileName", file.getOriginalName(),
                            "line", candidate.rawText() == null ? "" : candidate.rawText());
                    out.add(insert(batch, rowNo++, "", asLab ? "LAB_SCHEDULE" : "COURSE_SCHEDULE", lineRaw, fixed, "PENDING"));
                }
                return out;
            }
        }
        Map<String, Object> parsed = new LinkedHashMap<>();
        parsed.put("text", text);
        parsed.put("sourceType", "IMAGE_OCR");
        parsed.put("ocrConfigured", true);
        return List.of(insert(batch, 1, "IMAGE", "TEXT", raw, parsed, text.isBlank() ? "NEEDS_REVIEW" : "PENDING"));
    }

    /** 当前批次是否被显式指定为实验课导入（前端从日程页「实验课」视图进入时传入） */
    private boolean labRequested(DataImportBatch batch) {
        return "LAB_SCHEDULE".equals(batch.getImportType());
    }

    /** 按导入模式修正候选类型：实验课模式强转为 LAB_CLASS，否则原样返回 */
    private CourseScheduleCandidate fixedCandidate(CourseScheduleCandidate c, DataImportBatch batch) {
        return labRequested(batch) ? asLabClass(c) : c;
    }

    /** 把课程候选复制为实验课：scheduleType 改为 LAB_CLASS */
    private CourseScheduleCandidate asLabClass(CourseScheduleCandidate c) {
        return new CourseScheduleCandidate(c.semester(), c.weekday(), c.startTime(), c.endTime(),
                c.location(), c.courseName(), c.classNames(), c.weeks(), c.weekType(),
                c.teachers(), "LAB_CLASS", c.rawText());
    }
    /** 学生名单解析：仅管理员可用，只解析不写库；学院未知的行标记为需补充 */
    private List<DataImportCandidate> parseRoster(Workbook workbook, DataImportBatch batch,
                                                  DataFormatter formatter) throws Exception {
        List<StudentRosterParser.ParsedRow> rows = new ArrayList<>();
        for (Sheet sheet : workbook) {
            StudentRosterParser.SheetResult result = StudentRosterParser.detect(sheet, formatter);
            if (result != null) rows.addAll(result.rows());
        }
        if (rows.isEmpty()) {
            throw new BusinessException("未识别到学生名单结构：表头需包含“学号”和“姓名”，可选“学院”列");
        }
        batch.setDetectedType("STUDENT_ROSTER");
        List<DataImportCandidate> out = new ArrayList<>();
        for (StudentRosterParser.ParsedRow row : rows) out.add(insertRoster(batch, row));
        return out;
    }

    private DataImportCandidate insertRoster(DataImportBatch batch, StudentRosterParser.ParsedRow row) throws Exception {
        StudentRosterCandidate data = row.candidate();
        College college = data.collegeName() == null ? null : resolveCollege(data.collegeName());
        String status;
        if (data.studentNo() == null || data.displayName() == null) {
            status = "INVALID";
        } else if (findStudent(data.studentNo()) == null) {
            status = "STUDENT_NOT_FOUND";
        } else if (college == null) {
            status = "NEEDS_COLLEGE";
        } else {
            status = "PENDING";
        }
        StudentRosterCandidate saved = new StudentRosterCandidate(data.studentNo(), data.displayName(),
                data.collegeName(), college == null ? null : college.getId());
        return insert(batch, row.rowNo(), row.sheetName(), row.candidateType(), row.raw(), saved, status);
    }

    /** 按学院名称或编码精确匹配，不自动创建学院 */
    private College resolveCollege(String name) {
        String value = name == null ? "" : name.trim();
        if (value.isEmpty()) return null;
        return colleges.selectList(Wrappers.<College>lambdaQuery().eq(College::getEnabled, true)).stream()
                .filter(college -> value.equalsIgnoreCase(college.getCollegeName())
                        || value.equalsIgnoreCase(college.getCollegeCode()))
                .findFirst().orElse(null);
    }

    private User findStudent(String studentNo) {
        return users.selectOne(Wrappers.<User>lambdaQuery()
                .eq(User::getStudentNo, studentNo)
                .eq(User::getRole, "STUDENT")
                .last("LIMIT 1"));
    }

    /** 确认学生名单中的学院：写入学生账号，未知学院必须先选择学院 */
    @Transactional
    public StudentCollegeView confirmStudentCollege(Long candidateId, Long collegeId) throws Exception {
        UserContext.requireAdmin();
        DataImportCandidate candidate = candidates.selectById(candidateId);
        if (candidate == null || !UserContext.requireUserId().equals(candidate.getUserId())) {
            throw new BusinessException("导入记录不存在");
        }
        if (!"STUDENT_ROSTER".equals(candidate.getCandidateType())) {
            throw new BusinessException("该记录不是学生名单记录");
        }
        if ("CONFIRMED".equals(candidate.getStatus())) throw new BusinessException("该记录已经确认");
        StudentRosterCandidate data = json.readValue(candidate.getParsedJson(), StudentRosterCandidate.class);
        if (data.studentNo() == null) throw new BusinessException("该行缺少学号，无法确认");
        User student = findStudent(data.studentNo());
        if (student == null) throw new BusinessException("学生账号不存在，请先创建账号或核对学号");
        Long target = collegeId == null ? data.collegeId() : collegeId;
        if (target == null) throw new BusinessException("请选择学院后再确认");
        StudentCollegeView view = collegeService.setStudentCollege(student.getId(), target);
        StudentRosterCandidate saved = new StudentRosterCandidate(data.studentNo(), data.displayName(),
                data.collegeName(), target);
        candidate.setParsedJson(json.writeValueAsString(saved));
        candidate.setStatus("CONFIRMED");
        candidates.updateById(candidate);
        return view;
    }

    private DataImportCandidate insert(DataImportBatch batch, ScheduleTableParser.ParsedRow row) throws Exception {
        return insert(batch, row.rowNo(), row.sheetName(), row.candidateType(), row.raw(), row.candidate(), row.status());
    }

    private DataImportCandidate insert(DataImportBatch batch, GradeTableParser.ParsedRow row) throws Exception {
        return insert(batch, row.rowNo(), row.sheetName(), row.candidateType(), row.raw(), row.candidate(), row.status());
    }

    private DataImportCandidate insert(DataImportBatch batch, int rowNo, String sheet, String candidateType,
                                       Object raw, Object parsed, String status) throws Exception {
        DataImportCandidate c = new DataImportCandidate();
        c.setBatchId(batch.getId());
        c.setUserId(batch.getUserId());
        c.setRowNo(rowNo);
        c.setSourceSheet(sheet);
        c.setCandidateType(candidateType);
        c.setRawJson(json.writeValueAsString(raw));
        c.setParsedJson(json.writeValueAsString(parsed));
        c.setStatus(status);
        candidates.insert(c);
        return c;
    }

    public ImportBatchView get(Long id) {
        DataImportBatch batch = requireBatch(id);
        return new ImportBatchView(batch,
                candidates.selectList(Wrappers.<DataImportCandidate>lambdaQuery().eq(DataImportCandidate::getBatchId, id).orderByAsc(DataImportCandidate::getRowNo)),
                capabilities());
    }

    @Transactional
    public CourseSchedule confirmSchedule(Long candidateId, CourseScheduleCandidate edited) throws Exception {
        DataImportCandidate candidate = candidates.selectById(candidateId);
        if (candidate == null || !UserContext.requireUserId().equals(candidate.getUserId())) throw new BusinessException("导入记录不存在");
        // TEXT 候选（PDF/截图整段文字）允许人工填写后写入课表；确认后不锁死，可继续录入下一条
        boolean draft = "TEXT".equals(candidate.getCandidateType());
        if (!draft && !List.of("COURSE_SCHEDULE", "LAB_SCHEDULE").contains(candidate.getCandidateType())) {
            throw new BusinessException("该记录不是课表记录，请在对应模块中确认");
        }
        if (!draft && "CONFIRMED".equals(candidate.getStatus())) throw new BusinessException("该记录已经确认");
        CourseScheduleCandidate data = edited == null ? json.readValue(candidate.getParsedJson(), CourseScheduleCandidate.class) : edited;
        if (data.weekday() == null || data.weekday() < 1 || data.weekday() > 7 || data.courseName() == null || data.courseName().isBlank()) {
            throw new BusinessException("请补全课程名称和星期");
        }
        String semester = normalizeSemester(data.semester());
        Course course = courses.selectOne(Wrappers.<Course>lambdaQuery()
                .eq(Course::getUserId, candidate.getUserId())
                .eq(Course::getCourseName, data.courseName().trim())
                .eq(Course::getSemester, semester)
                .last("LIMIT 1"));
        if (course == null) {
            course = new Course();
            course.setUserId(candidate.getUserId());
            course.setCourseName(data.courseName().trim());
            course.setTeacher(data.teachers());
            course.setSemester(semester);
            courses.insert(course);
        }
        LocalTime start = parseTime(data.startTime());
        LocalTime end = parseTime(data.endTime());
        String weeks = data.weeks() == null ? "" : data.weeks().trim();
        String scheduleType = data.scheduleType() == null ? "COURSE" : data.scheduleType();
        CourseSchedule schedule = findExistingSchedule(course.getId(), data.weekday(), start, end, weeks, scheduleType);
        if (schedule == null) {
            schedule = new CourseSchedule();
            schedule.setCourseId(course.getId());
            schedule.setWeekday(data.weekday());
            schedule.setStartTime(start);
            schedule.setEndTime(end);
            schedule.setWeeks(weeks);
            String weekType = data.weekType() == null || data.weekType().isBlank() ? "ALL" : data.weekType();
            if ("UNKNOWN".equals(weekType)) weekType = "ALL"; // 隔周无法判断时默认每周，由人工调整
            schedule.setWeekType(weekType);
            schedule.setScheduleType(scheduleType);
            schedule.setLocation(data.location());
            schedules.insert(schedule);
        }
        if (draft) {
            // 文本候选是"可反复录入的草稿"：保留 OCR 原文，记录已写入的条数，状态仍为 PENDING
            Map<String, Object> parsed = new LinkedHashMap<>();
            parsed.put("text", textOf(candidate));
            int written = writtenCount(candidate) + 1;
            parsed.put("writtenCount", written);
            parsed.put("sourceType", "PDF_TEXT");
            candidate.setParsedJson(json.writeValueAsString(parsed));
            candidates.updateById(candidate);
            return schedule;
        }
        candidate.setParsedJson(json.writeValueAsString(data));
        candidate.setStatus("CONFIRMED");
        candidates.updateById(candidate);
        return schedule;
    }

    /** 从文本候选的 parsedJson 中取出 OCR 原文 */
    private String textOf(DataImportCandidate candidate) {
        try {
            Map<?, ?> parsed = json.readValue(candidate.getParsedJson(), Map.class);
            Object text = parsed.get("text");
            return text == null ? "" : String.valueOf(text);
        } catch (Exception e) {
            return "";
        }
    }

    /** 文本候选累计已写入课表的条数 */
    private int writtenCount(DataImportCandidate candidate) {
        try {
            Map<?, ?> parsed = json.readValue(candidate.getParsedJson(), Map.class);
            Object count = parsed.get("writtenCount");
            return count == null ? 0 : Integer.parseInt(String.valueOf(count));
        } catch (Exception e) {
            return 0;
        }
    }

    /** 学期为空时兜底当前学期，避免课程写入后在周视图按学期查不到 */
    private String normalizeSemester(String semester) {
        if (semester != null && !semester.isBlank()) return semester.trim();
        cn.edu.sdu.assistant.semester.entity.Semester current = semesterMapper.selectOne(
                Wrappers.<cn.edu.sdu.assistant.semester.entity.Semester>lambdaQuery()
                        .eq(cn.edu.sdu.assistant.semester.entity.Semester::getCurrentFlag, 1).last("LIMIT 1"));
        if (current == null) return "";
        return current.getAcademicYear() + "-" + current.getTerm();
    }

    @Transactional
    public GradeRecord confirmGrade(Long candidateId, GradeCandidate edited) throws Exception {
        DataImportCandidate candidate = candidates.selectById(candidateId);
        if (candidate == null || !UserContext.requireUserId().equals(candidate.getUserId())) throw new BusinessException("导入记录不存在");
        if (!"GRADE".equals(candidate.getCandidateType())) {
            throw new BusinessException("该记录不是成绩记录，请在对应模块中确认");
        }
        if ("CONFIRMED".equals(candidate.getStatus())) throw new BusinessException("该记录已经确认");
        GradeCandidate data = edited == null ? json.readValue(candidate.getParsedJson(), GradeCandidate.class) : edited;
        String courseName = data.courseName() == null ? "" : data.courseName().trim();
        if (courseName.isBlank()) throw new BusinessException("请填写课程名称");
        String semester = data.semester() == null ? "" : data.semester().trim();
        if (!semester.matches("^\\d{4}-\\d{4}-[12]$")) throw new BusinessException("学期格式应为2025-2026-1或2025-2026-2");
        if (data.credit() == null || data.credit().signum() <= 0) throw new BusinessException("请填写大于 0 的学分");
        if (data.passed() == null) throw new BusinessException("请明确选择是否通过，系统不会根据分数推断");
        if (data.score() != null && (data.score().signum() < 0 || data.score().compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new BusinessException("百分制成绩应在 0-100 之间");
        }
        if (data.gradePoint() != null && data.gradePoint().signum() < 0) throw new BusinessException("原始绩点不能小于 0");
        DataImportBatch batch = batches.selectById(candidate.getBatchId());
        GradeRequest request = new GradeRequest(data.courseCode(), courseName, semester, null,
                data.credit(), data.score(), data.gradePoint(), data.passed(), data.includedInGpa(), true,
                batch == null ? null : batch.getAttachmentId());
        GradeRecord grade = academic.createGrade(request);
        GradeCandidate saved = new GradeCandidate(data.courseCode(), courseName, semester,
                data.credit(), data.score(), data.gradePoint(), data.passed(), data.includedInGpa());
        candidate.setParsedJson(json.writeValueAsString(saved));
        candidate.setStatus("CONFIRMED");
        candidates.updateById(candidate);
        return grade;
    }

    private CourseSchedule findExistingSchedule(Long courseId, Integer weekday, LocalTime start, LocalTime end, String weeks, String scheduleType) {
        LambdaQueryWrapper<CourseSchedule> query = Wrappers.<CourseSchedule>lambdaQuery()
                .eq(CourseSchedule::getCourseId, courseId)
                .eq(CourseSchedule::getWeekday, weekday)
                .eq(CourseSchedule::getScheduleType, scheduleType);
        if (start == null) query.isNull(CourseSchedule::getStartTime); else query.eq(CourseSchedule::getStartTime, start);
        if (end == null) query.isNull(CourseSchedule::getEndTime); else query.eq(CourseSchedule::getEndTime, end);
        if (weeks.isEmpty()) query.and(w -> w.isNull(CourseSchedule::getWeeks).or().eq(CourseSchedule::getWeeks, ""));
        else query.eq(CourseSchedule::getWeeks, weeks);
        return schedules.selectOne(query.last("LIMIT 1"));
    }

    private LocalTime parseTime(String value) {
        try {
            return value == null || value.isBlank() ? null : LocalTime.parse(value);
        } catch (Exception e) {
            throw new BusinessException("时间格式应为 HH:mm");
        }
    }

    private DataImportBatch requireBatch(Long id) {
        DataImportBatch batch = batches.selectById(id);
        if (batch == null || !UserContext.requireUserId().equals(batch.getUserId())) throw new BusinessException("导入批次不存在");
        return batch;
    }
}
