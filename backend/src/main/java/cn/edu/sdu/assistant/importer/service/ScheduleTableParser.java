package cn.edu.sdu.assistant.importer.service;

import cn.edu.sdu.assistant.importer.dto.CourseScheduleCandidate;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 按表头识别课程表/实验安排表，只处理“长表”结构（每行一条安排）。
 * 网格型课表由 {@link GridScheduleParser} 处理；两者都不匹配时返回 null 由调用方提示。
 */
public final class ScheduleTableParser {
    public record ParsedRow(int rowNo, String sheetName, String candidateType, Map<String, String> raw, CourseScheduleCandidate candidate, String status) {}
    public record SheetResult(String tableType, String semester, int headerRow, List<ParsedRow> rows) {}

    private static final Pattern SEMESTER = Pattern.compile("(\\d{4})\\s*[-—]\\s*(\\d{4}).*第\\s*([一二12])\\s*学期");
    private static final Pattern CLOCK = Pattern.compile("^\\d{1,2}:\\d{2}$");

    private ScheduleTableParser() {}

    public static SheetResult detect(Sheet sheet, DataFormatter formatter) {
        int headerRow = -1, weekdayCol = -1, timeCol = -1, locationCol = -1, contentCol = -1, teacherCol = -1, weeksCol = -1;
        String semester = "";
        String contentHeader = "";
        int lastScan = Math.min(sheet.getLastRowNum(), 12);
        for (int r = 0; r <= lastScan; r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            if (r == 0) semester = parseSemester(cell(sheet, row, 0, formatter));
            if (headerRow >= 0) continue;
            Map<String, Integer> cols = headerColumns(sheet, row, formatter);
            if (!cols.containsKey("weekday") || !cols.containsKey("content")) continue;
            headerRow = r;
            weekdayCol = cols.get("weekday");
            contentCol = cols.get("content");
            timeCol = cols.getOrDefault("time", -1);
            locationCol = cols.getOrDefault("location", -1);
            teacherCol = cols.getOrDefault("teacher", -1);
            weeksCol = cols.getOrDefault("weeks", -1);
            contentHeader = cell(sheet, row, contentCol, formatter);
        }
        if (headerRow < 0) return null;
        String tableType = contentHeader.contains("实验") ? "LAB_SCHEDULE" : "COURSE_SCHEDULE";
        List<ParsedRow> rows = new ArrayList<>();
        for (int r = headerRow + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            String weekdayText = cell(sheet, row, weekdayCol, formatter);
            String content = cell(sheet, row, contentCol, formatter);
            if (weekdayText.isBlank() || content.isBlank()) continue;
            String time = timeCol < 0 ? "" : cell(sheet, row, timeCol, formatter);
            String location = locationCol < 0 ? "" : cell(sheet, row, locationCol, formatter);
            String teacher = teacherCol < 0 ? "" : cell(sheet, row, teacherCol, formatter);
            String weeks = weeksCol < 0 ? "" : cell(sheet, row, weeksCol, formatter);
            CourseScheduleCandidate parsed = parseRow(semester, weekdayText, time, location, content, teacher, weeks, tableType);
            Map<String, String> raw = new LinkedHashMap<>();
            raw.put("weekday", weekdayText);
            raw.put("time", time);
            raw.put("location", location);
            raw.put("content", content);
            String status = parsed.courseName().isBlank() || parsed.weekday() == 0 || parsed.startTime().isBlank() ? "NEEDS_REVIEW" : "PENDING";
            rows.add(new ParsedRow(r + 1, sheet.getSheetName(), tableType, raw, parsed, status));
        }
        return new SheetResult(tableType, semester, headerRow + 1, rows);
    }

    private static Map<String, Integer> headerColumns(Sheet sheet, Row row, DataFormatter formatter) {
        Map<String, Integer> cols = new LinkedHashMap<>();
        for (int c = 0; c < row.getLastCellNum(); c++) {
            String text = cell(sheet, row, c, formatter).replace(" ", "");
            if (text.isEmpty()) continue;
            if (text.contains("编号") || text.contains("代码")) continue;
            if (text.contains("周次")) { cols.putIfAbsent("weeks", c); continue; }
            if (text.contains("星期") || text.equals("周")) { cols.putIfAbsent("weekday", c); continue; }
            if (text.contains("时间") || text.contains("节次")) { cols.putIfAbsent("time", c); continue; }
            if (text.contains("机房") || text.contains("地点") || text.contains("教室")) { cols.putIfAbsent("location", c); continue; }
            if (text.contains("教师") || text.contains("老师")) { cols.putIfAbsent("teacher", c); continue; }
            if (text.contains("实验课程") || text.contains("课程名") || text.equals("课程") || text.contains("课程安排") || text.contains("教学内容")) { cols.putIfAbsent("content", c); }
        }
        return cols;
    }

    private static CourseScheduleCandidate parseRow(String semester, String weekdayText, String time, String location,
                                                    String content, String teacher, String weeksColumn, String tableType) {
        String[] times = time.replace('—', '-').replace('－', '-').replace('~', '-').replace('至', '-').split("-");
        String start = times.length > 0 ? times[0].trim() : "";
        String end = times.length > 1 ? times[1].trim() : "";
        if (!CLOCK.matcher(start).matches()) start = "";
        if (!CLOCK.matcher(end).matches()) end = "";
        String normalized = content.replace('，', ',').replace('、', ',').replace('\n', ',');
        List<String> parts = Arrays.stream(normalized.split(",")).map(String::trim).filter(s -> !s.isBlank()).toList();
        String courseName = parts.isEmpty() ? "" : parts.getFirst();
        int weekIndex = -1;
        for (int i = 1; i < parts.size(); i++) {
            if (parts.get(i).contains("周")) { weekIndex = i; break; }
        }
        String classNames = weekIndex > 1 ? String.join(",", parts.subList(1, weekIndex)) : "";
        String weeks = weeksColumn.isBlank() ? (weekIndex >= 0 ? parts.get(weekIndex) : "") : weeksColumn.trim();
        String teachers = teacher.isBlank()
                ? (weekIndex >= 0 && weekIndex + 1 < parts.size() ? String.join(",", parts.subList(weekIndex + 1, parts.size())) : "")
                : teacher.trim();
        String weekType = WeekTypeParser.parse(weeks);
        return new CourseScheduleCandidate(semester, weekday(weekdayText), start, end, location.trim(), courseName,
                classNames, weeks, weekType, teachers, "LAB_SCHEDULE".equals(tableType) ? "LAB_CLASS" : "COURSE", content);
    }

    public static String parseSemester(String title) {
        if (title == null) return "";
        Matcher m = SEMESTER.matcher(title);
        return m.find() ? m.group(1) + "-" + m.group(2) + "-" + ("一".equals(m.group(3)) || "1".equals(m.group(3)) ? "1" : "2") : "";
    }

    /**
     * 识别星期几，返回 1-7，未识别返回 0。
     * 兼容写法：
     *  - 中文：星期一/周一/一/1、星期天/周日/日/天/7
     *  - 时段后缀：周一上午、周二下午、Wednesday Morning
     *  - 括号备注：周一(上午)、周二[实验]
     *  - 英文：Monday/Mon/Tuesday/Tue 等（大小写不敏感）
     *  - 任意空白字符（空格、换行、tab）
     */
    static int weekday(String text) {
        if (text == null || text.isBlank()) return 0;
        // 1) 去掉括号备注（圆括号/方括号，含中英文）
        String value = text.replaceAll("[\\(（\\[【][^\\)）\\]】]*[\\)）\\]】]", "");
        // 2) 去掉所有空白字符（含换行、tab）
        value = value.replaceAll("\\s+", "");
        // 3) 去掉时段后缀词（中英文）
        value = value.replaceAll("(?i)(上午|下午|晚上|早上|早晨|夜晚|Morning|Afternoon|Evening|AM|PM)", "");
        // 4) 去掉"星期""周"前缀
        value = value.replace("星期", "").replace("周", "");
        // 5) 中文/数字识别
        switch (value) {
            case "一", "1": return 1;
            case "二", "2": return 2;
            case "三", "3": return 3;
            case "四", "4": return 4;
            case "五", "5": return 5;
            case "六", "6": return 6;
            case "日", "天", "7": return 7;
            default: break;
        }
        // 6) 英文识别（大小写不敏感）
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "monday", "mon" -> 1;
            case "tuesday", "tue", "tues" -> 2;
            case "wednesday", "wed" -> 3;
            case "thursday", "thu", "thur", "thurs" -> 4;
            case "friday", "fri" -> 5;
            case "saturday", "sat" -> 6;
            case "sunday", "sun" -> 7;
            default -> 0;
        };
    }

    private static String cell(Sheet sheet, Row row, int col, DataFormatter formatter) {
        if (col < 0) return "";
        Cell cell = row.getCell(col);
        String value = cell == null ? "" : formatter.formatCellValue(cell).trim();
        if (!value.isEmpty()) return value;
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            if (!region.isInRange(row.getRowNum(), col)) continue;
            Row top = sheet.getRow(region.getFirstRow());
            if (top == null) return "";
            Cell merged = top.getCell(region.getFirstColumn());
            return merged == null ? "" : formatter.formatCellValue(merged).trim();
        }
        return "";
    }

    public static String normalizeTableType(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }
}
