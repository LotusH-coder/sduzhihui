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
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 识别“网格型”课表：表头为星期一…星期日，左侧一列为节次，单元格内为多行课程信息。
 * 兼容合并单元格（课程跨多节），只在合并区域首个单元格生成一条候选，避免重复。
 * 单元格内按内容自动识别课程名、教师、地点、周次与时间，顺序不敏感。
 */
public final class GridScheduleParser {

    private static final Pattern CLOCK_RANGE = Pattern.compile(
            "(\\d{1,2})\\s*[:：]\\s*(\\d{2})\\s*[-—~～至]\\s*(\\d{1,2})\\s*[:：]\\s*(\\d{2})");
    private static final Pattern SINGLE_CLOCK = Pattern.compile("^(\\d{1,2})\\s*[:：]\\s*(\\d{2})$");
    private static final Pattern ROOM_CODE = Pattern.compile("^[A-Za-z]?\\d{2,4}(\\s*[-—]\\s*\\d{2,4})?$");
    private static final Pattern TEACHER_NAME = Pattern.compile("^[\\u4e00-\\u9fa5·]{2,4}$");
    private static final List<String> LOCATION_WORDS = List.of("楼", "室", "馆", "场", "中心", "校区", "机房", "基地", "学院");

    private GridScheduleParser() {}

    public static ScheduleTableParser.SheetResult detect(Sheet sheet, DataFormatter formatter) {
        Map<Integer, Integer> dayColumns = new TreeMap<>();
        int headerRow = -1;
        int scanTo = Math.min(sheet.getLastRowNum(), 12);
        for (int r = 0; r <= scanTo; r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            Map<Integer, Integer> found = new TreeMap<>();
            for (int c = 0; c < row.getLastCellNum(); c++) {
                int weekday = ScheduleTableParser.weekday(cell(sheet, row, c, formatter));
                if (weekday > 0 && !found.containsValue(weekday)) found.put(c, weekday);
            }
            if (found.size() > dayColumns.size()) {
                dayColumns = found;
                headerRow = r;
            }
        }
        if (headerRow < 0 || dayColumns.size() < 3) return null;

        int firstDayCol = dayColumns.keySet().iterator().next();
        if (firstDayCol <= 0) return null;
        int periodCol = firstDayCol - 1;
        Row header = sheet.getRow(headerRow);
        for (int c = 0; c < firstDayCol; c++) {
            String text = cell(sheet, header, c, formatter).replace(" ", "");
            if (text.contains("节") || text.contains("时间")) { periodCol = c; break; }
        }

        String semester = findSemester(sheet, headerRow, formatter);
        boolean lab = sheet.getSheetName().contains("实验");
        if (!lab) {
            for (int r = 0; r <= Math.min(headerRow, 4) && !lab; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                for (int c = 0; c < Math.min(row.getLastCellNum(), 4); c++) {
                    if (cell(sheet, row, c, formatter).contains("实验")) { lab = true; break; }
                }
            }
        }
        String tableType = lab ? "LAB_SCHEDULE" : "COURSE_SCHEDULE";

        List<ScheduleTableParser.ParsedRow> rows = new ArrayList<>();
        for (int r = headerRow + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            String period = cell(sheet, row, periodCol, formatter);
            for (Map.Entry<Integer, Integer> day : dayColumns.entrySet()) {
                CellValue value = readCell(sheet, row, day.getKey(), formatter);
                if (value.text().isBlank() || value.mergedContinuation()) continue;
                rows.add(parseCell(sheet.getSheetName(), r + 1, semester, day.getValue(), period, value.text(), tableType));
            }
        }
        if (rows.isEmpty()) return null;
        return new ScheduleTableParser.SheetResult(tableType, semester, headerRow + 1, rows);
    }

    private static ScheduleTableParser.ParsedRow parseCell(String sheetName, int rowNo, String semester,
                                                           int weekday, String period, String content, String tableType) {
        String start = "";
        String end = "";
        Matcher range = CLOCK_RANGE.matcher(period);
        if (range.find()) {
            start = pad(range.group(1)) + ":" + range.group(2);
            end = pad(range.group(3)) + ":" + range.group(4);
        }

        List<String> lines = new ArrayList<>(Arrays.stream(content.split("\\r?\\n"))
                .map(String::trim).filter(line -> !line.isBlank()).toList());
        String weeks = "";
        String location = "";
        String timeText = "";
        List<String> remaining = new ArrayList<>();
        for (String line : lines) {
            if (weeks.isBlank() && isWeeks(line)) { weeks = line; continue; }
            if (location.isBlank() && isLocation(line)) { location = line; continue; }
            if (timeText.isBlank() && looksLikeTime(line)) { timeText = line; continue; }
            remaining.add(line);
        }
        if (start.isBlank() && !timeText.isBlank()) {
            Matcher single = SINGLE_CLOCK.matcher(timeText);
            if (single.matches()) start = pad(single.group(1)) + ":" + single.group(2);
        }

        String courseName = remaining.isEmpty() ? "" : remaining.removeFirst();
        // 多教师场景：单元格内可能多个教师各占一行，也可能一行内用顿号/逗号/斜杠等分隔
        // 统一收集到列表后按英文逗号拼接，与长表解析保持一致的存储约定
        List<String> teacherList = new ArrayList<>();
        String classNames = "";
        for (String line : remaining) {
            if (looksLikeTeacherLine(line)) {
                teacherList.addAll(splitTeachers(line));
                continue;
            }
            if (classNames.isBlank() && (line.contains("班") || line.contains("级") || line.contains("专业"))) {
                classNames = line;
                continue;
            }
            if (teacherList.isEmpty()) teacherList.add(line.trim());
            else classNames = classNames.isBlank() ? line : classNames + "," + line;
        }
        String teacher = String.join(",", teacherList);

        String status = courseName.isBlank() || weekday == 0 || start.isBlank() ? "NEEDS_REVIEW" : "PENDING";
        String weekType = WeekTypeParser.parse(weeks);
        // 隔周无法判断时让用户确认
        if ("UNKNOWN".equals(weekType)) status = "NEEDS_REVIEW";
        CourseScheduleCandidate candidate = new CourseScheduleCandidate(semester, weekday, start, end,
                location, courseName, classNames, weeks, weekType, teacher,
                "LAB_SCHEDULE".equals(tableType) ? "LAB_CLASS" : "COURSE", content);

        Map<String, String> raw = new LinkedHashMap<>();
        raw.put("weekday", "星期" + "一二三四五六日".charAt(weekday - 1));
        raw.put("period", period);
        raw.put("content", content);
        return new ScheduleTableParser.ParsedRow(rowNo, sheetName, tableType, raw, candidate, status);
    }

    private static boolean isWeeks(String line) {
        return line.contains("周") && (line.matches(".*\\d.*") || line.contains("单") || line.contains("双"));
    }

    private static boolean isLocation(String line) {
        if (ROOM_CODE.matcher(line.replace(" ", "")).matches()) return true;
        return LOCATION_WORDS.stream().anyMatch(line::contains);
    }

    private static boolean looksLikeTime(String line) {
        return CLOCK_RANGE.matcher(line).find() || SINGLE_CLOCK.matcher(line.replace(" ", "")).matches();
    }

    private static boolean looksLikeTeacher(String line) {
        return TEACHER_NAME.matcher(line).matches() || line.contains("老师") || line.contains("教授");
    }

    /**
     * 判断整行是否为教师行：支持单教师与多教师分隔写法。
     * 单段沿用 looksLikeTeacher（2-4 字中文名 / 含"老师""教授"）；
     * 多段要求每段都是 2-4 字纯中文名，避免把"高等数学,线性代数"这类课程名误判为教师。
     */
    private static boolean looksLikeTeacherLine(String line) {
        List<String> parts = splitTeachers(line);
        if (parts.isEmpty()) return false;
        if (parts.size() == 1) return looksLikeTeacher(parts.getFirst());
        return parts.stream().allMatch(part -> TEACHER_NAME.matcher(part).matches());
    }

    /** 按常见分隔符（顿号/中英文逗号/斜杠/分号/空白）拆分教师姓名，过滤空段。 */
    private static List<String> splitTeachers(String line) {
        if (line == null || line.isBlank()) return List.of();
        return Arrays.stream(line.split("[、，,/\\\\;；\\s]+"))
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .toList();
    }

    private static String pad(String value) {
        return value.length() == 1 ? "0" + value : value;
    }

    private static String findSemester(Sheet sheet, int headerRow, DataFormatter formatter) {
        for (int r = 0; r <= Math.min(headerRow, sheet.getLastRowNum()); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            for (int c = 0; c < Math.min(row.getLastCellNum(), 6); c++) {
                String semester = ScheduleTableParser.parseSemester(cell(sheet, row, c, formatter));
                if (!semester.isBlank()) return semester;
            }
        }
        return "";
    }

    private record CellValue(String text, boolean mergedContinuation) {}

    /** 读取单元格；合并区域仅在左上角返回内容，其余位置标记为延续以去重。 */
    private static CellValue readCell(Sheet sheet, Row row, int col, DataFormatter formatter) {
        Cell cell = row.getCell(col);
        if (cell != null) {
            String value = formatter.formatCellValue(cell).trim();
            if (!value.isEmpty()) return new CellValue(value, false);
        }
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            if (!region.isInRange(row.getRowNum(), col)) continue;
            Row top = sheet.getRow(region.getFirstRow());
            Cell merged = top == null ? null : top.getCell(region.getFirstColumn());
            String value = merged == null ? "" : formatter.formatCellValue(merged).trim();
            boolean continuation = region.getFirstRow() != row.getRowNum() || region.getFirstColumn() != col;
            return new CellValue(value, continuation || value.isEmpty());
        }
        return new CellValue("", false);
    }

    private static String cell(Sheet sheet, Row row, int col, DataFormatter formatter) {
        if (row == null || col < 0) return "";
        Cell cell = row.getCell(col);
        String value = cell == null ? "" : formatter.formatCellValue(cell).trim();
        if (!value.isEmpty()) return value;
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            if (!region.isInRange(row.getRowNum(), col)) continue;
            Row top = sheet.getRow(region.getFirstRow());
            Cell merged = top == null ? null : top.getCell(region.getFirstColumn());
            return merged == null ? "" : formatter.formatCellValue(merged).trim();
        }
        return "";
    }
}
