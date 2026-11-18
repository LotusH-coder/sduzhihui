package cn.edu.sdu.assistant.importer.service;

import cn.edu.sdu.assistant.importer.dto.StudentRosterCandidate;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学生名单解析：只读取学号、姓名与学院名称，不自动创建学院或学生账号。
 * 学院是否可匹配、学生是否存在由导入服务结合数据库判断。
 */
public final class StudentRosterParser {
    public record ParsedRow(int rowNo, String sheetName, String candidateType, Map<String, String> raw,
                            StudentRosterCandidate candidate) {}
    public record SheetResult(List<ParsedRow> rows) {}

    private StudentRosterParser() {}

    public static SheetResult detect(Sheet sheet, DataFormatter formatter) {
        int headerRow = -1;
        int noCol = -1, nameCol = -1, collegeCol = -1;
        int lastScan = Math.min(sheet.getLastRowNum(), 12);
        for (int r = 0; r <= lastScan; r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            Map<String, Integer> cols = headerColumns(row, formatter);
            if (cols.containsKey("studentNo") && cols.containsKey("name")) {
                headerRow = r;
                noCol = cols.get("studentNo");
                nameCol = cols.get("name");
                collegeCol = cols.getOrDefault("college", -1);
                break;
            }
        }
        if (headerRow < 0) return null;
        List<ParsedRow> rows = new ArrayList<>();
        for (int r = headerRow + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            String studentNo = cell(row, noCol, formatter).replace(" ", "");
            String name = cell(row, nameCol, formatter).replace(" ", "");
            if (studentNo.isBlank() && name.isBlank()) continue;
            String collegeName = collegeCol < 0 ? "" : cell(row, collegeCol, formatter);
            Map<String, String> raw = new LinkedHashMap<>();
            raw.put("studentNo", studentNo);
            raw.put("displayName", name);
            raw.put("collegeName", collegeName);
            rows.add(new ParsedRow(r + 1, sheet.getSheetName(), "STUDENT_ROSTER", raw,
                    new StudentRosterCandidate(studentNo.isBlank() ? null : studentNo,
                            name.isBlank() ? null : name,
                            collegeName.isBlank() ? null : collegeName, null)));
        }
        return rows.isEmpty() ? null : new SheetResult(rows);
    }

    private static Map<String, Integer> headerColumns(Row row, DataFormatter formatter) {
        Map<String, Integer> cols = new LinkedHashMap<>();
        for (Cell cell : row) {
            String value = formatter.formatCellValue(cell).replace(" ", "");
            if (value.isEmpty()) continue;
            if (!cols.containsKey("studentNo") && value.contains("学号")) cols.put("studentNo", cell.getColumnIndex());
            else if (!cols.containsKey("name") && value.contains("姓名")) cols.put("name", cell.getColumnIndex());
            else if (!cols.containsKey("college") && (value.contains("学院") || value.contains("院系"))) {
                cols.put("college", cell.getColumnIndex());
            }
        }
        return cols;
    }

    private static String cell(Row row, int column, DataFormatter formatter) {
        if (column < 0) return "";
        return formatter.formatCellValue(row.getCell(column)).trim();
    }
}
