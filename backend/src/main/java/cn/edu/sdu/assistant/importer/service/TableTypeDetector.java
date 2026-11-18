package cn.edu.sdu.assistant.importer.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;

/** 识别当前不支持的表格类型，用于给出明确的提示，而不是解析出错误的课表。 */
public final class TableTypeDetector {
    private TableTypeDetector() {}

    public static String detect(Workbook workbook, DataFormatter formatter) {
        for (Sheet sheet : workbook) {
            StringBuilder header = new StringBuilder();
            int last = Math.min(sheet.getLastRowNum(), 5);
            for (int r = 0; r <= last; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                for (Cell cell : row) header.append(formatter.formatCellValue(cell).replace(" ", "")).append('|');
            }
            String text = header.toString();
            if (text.contains("大类") && (text.contains("活动名称") || text.contains("活动标准名称"))) return "ASSESSMENT";
            if (text.contains("学号") && text.contains("姓名")) return "STUDENT_ROSTER";
            if (text.contains("学分") && (text.contains("成绩") || text.contains("绩点")) && (text.contains("课程名"))) return "GRADE";
        }
        return null;
    }
}
