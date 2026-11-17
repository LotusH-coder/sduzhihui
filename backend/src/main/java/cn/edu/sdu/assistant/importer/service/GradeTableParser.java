package cn.edu.sdu.assistant.importer.service;

import cn.edu.sdu.assistant.importer.dto.GradeCandidate;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 按表头识别成绩表。只读取表格中的原始学分、百分制成绩与原始绩点，
 * 不推断是否通过，也不套用任何学校 GPA 换算公式；缺少关键字段的行标记为需补充。
 */
public final class GradeTableParser {
    public record ParsedRow(int rowNo, String sheetName, String candidateType, Map<String, String> raw, GradeCandidate candidate, String status) {}
    public record SheetResult(String semester, int headerRow, List<ParsedRow> rows) {}

    private static final Pattern SEMESTER_CODE = Pattern.compile("(\\d{4})\\s*[-—]\\s*(\\d{4})\\s*[-—]\\s*([12])");
    private static final Pattern NUMBER = Pattern.compile("^\\d{1,3}(\\.\\d{1,2})?$");
    private static final List<String> SUMMARY_WORDS = List.of("合计", "总计", "平均", "小计", "GPA", "总学分");

    private GradeTableParser() {}

    public static SheetResult detect(Sheet sheet, DataFormatter formatter) {
        int headerRow = -1;
        int codeCol = -1, nameCol = -1, creditCol = -1, scoreCol = -1, pointCol = -1;
        int semesterCol = -1, passedCol = -1, includedCol = -1;
        String semester = "";
        int lastScan = Math.min(sheet.getLastRowNum(), 12);
        for (int r = 0; r <= lastScan; r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            if (r == 0) semester = parseSemester(cell(sheet, row, 0, formatter));
            if (headerRow >= 0) continue;
            Map<String, Integer> cols = headerColumns(sheet, row, formatter);
            if (!cols.containsKey("name") || !cols.containsKey("credit")
                    || (!cols.containsKey("score") && !cols.containsKey("point"))) continue;
            headerRow = r;
            codeCol = cols.getOrDefault("code", -1);
            nameCol = cols.get("name");
            creditCol = cols.get("credit");
            scoreCol = cols.getOrDefault("score", -1);
            pointCol = cols.getOrDefault("point", -1);
            semesterCol = cols.getOrDefault("semester", -1);
            passedCol = cols.getOrDefault("passed", -1);
            includedCol = cols.getOrDefault("included", -1);
        }
        if (headerRow < 0) return null;
        List<ParsedRow> rows = new ArrayList<>();
        for (int r = headerRow + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            String courseName = cell(sheet, row, nameCol, formatter);
            if (courseName.isBlank() || isSummary(courseName)) continue;
            String courseCode = codeCol < 0 ? "" : cell(sheet, row, codeCol, formatter);
            String creditText = cell(sheet, row, creditCol, formatter);
            String scoreText = scoreCol < 0 ? "" : cell(sheet, row, scoreCol, formatter);
            String pointText = pointCol < 0 ? "" : cell(sheet, row, pointCol, formatter);
            String passedText = passedCol < 0 ? "" : cell(sheet, row, passedCol, formatter);
            String includedText = includedCol < 0 ? "" : cell(sheet, row, includedCol, formatter);
            String rowSemester = semesterCol < 0 ? "" : parseSemester(cell(sheet, row, semesterCol, formatter));
            String useSemester = rowSemester.isBlank() ? semester : rowSemester;
            BigDecimal credit = number(creditText);
            BigDecimal score = number(scoreText);
            BigDecimal point = number(pointText);
            Boolean passed = parsePassed(passedText);
            Boolean included = parseIncluded(includedText);
            GradeCandidate candidate = new GradeCandidate(courseCode.isBlank() ? null : courseCode,
                    courseName, useSemester, credit, score, point, passed, included);
            Map<String, String> raw = new LinkedHashMap<>();
            raw.put("courseCode", courseCode);
            raw.put("courseName", courseName);
            raw.put("credit", creditText);
            raw.put("score", scoreText);
            raw.put("gradePoint", pointText);
            raw.put("semester", useSemester);
            boolean complete = credit != null && credit.signum() > 0 && !useSemester.isBlank() && passed != null;
            rows.add(new ParsedRow(r + 1, sheet.getSheetName(), "GRADE", raw, candidate,
                    complete ? "PENDING" : "NEEDS_REVIEW"));
        }
        return new SheetResult(semester, headerRow + 1, rows);
    }

    private static Map<String, Integer> headerColumns(Sheet sheet, Row row, DataFormatter formatter) {
        Map<String, Integer> cols = new LinkedHashMap<>();
        for (int c = 0; c < row.getLastCellNum(); c++) {
            String text = cell(sheet, row, c, formatter).replace(" ", "");
            if (text.isEmpty()) continue;
            if (text.contains("学号") || text.contains("姓名") || text.contains("班级")) continue;
            if (text.contains("计入")) { cols.putIfAbsent("included", c); continue; }
            if (text.contains("绩点")) { cols.putIfAbsent("point", c); continue; }
            if (text.contains("学分")) { cols.putIfAbsent("credit", c); continue; }
            if (text.contains("课程代码") || text.contains("课程编号") || text.equals("课程号")) { cols.putIfAbsent("code", c); continue; }
            if (text.contains("课程名称") || text.equals("课程名") || text.equals("课程")) { cols.putIfAbsent("name", c); continue; }
            if (text.contains("成绩") || text.contains("总评") || text.contains("分数")) { cols.putIfAbsent("score", c); continue; }
            if (text.contains("学期")) { cols.putIfAbsent("semester", c); continue; }
            if (text.contains("通过")) { cols.putIfAbsent("passed", c); }
        }
        return cols;
    }

    static String parseSemester(String text) {
        String bySchedule = ScheduleTableParser.parseSemester(text);
        if (!bySchedule.isBlank()) return bySchedule;
        Matcher m = SEMESTER_CODE.matcher(text == null ? "" : text);
        return m.find() ? m.group(1) + "-" + m.group(2) + "-" + m.group(3) : "";
    }

    private static boolean isSummary(String courseName) {
        String value = courseName.replace(" ", "");
        return SUMMARY_WORDS.stream().anyMatch(value::contains);
    }

    private static BigDecimal number(String text) {
        String value = text == null ? "" : text.trim();
        if (!NUMBER.matcher(value).matches()) return null;
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Boolean parsePassed(String text) {
        String value = text == null ? "" : text.replace(" ", "");
        if (value.isEmpty()) return null;
        if (value.contains("不通过") || value.contains("未通过") || value.contains("不合格")) return false;
        return switch (value.toUpperCase()) {
            case "是", "通过", "合格", "Y", "YES", "1", "TRUE" -> true;
            case "否", "N", "NO", "0", "FALSE" -> false;
            default -> null;
        };
    }

    private static Boolean parseIncluded(String text) {
        String value = text == null ? "" : text.replace(" ", "");
        if (value.isEmpty()) return null;
        if (value.contains("不计入") || value.contains("否")) return false;
        if (value.contains("计入") || value.contains("是")) return true;
        return null;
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
}
