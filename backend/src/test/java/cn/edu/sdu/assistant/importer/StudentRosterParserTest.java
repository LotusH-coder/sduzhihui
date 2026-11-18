package cn.edu.sdu.assistant.importer;

import cn.edu.sdu.assistant.importer.service.StudentRosterParser;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 学生名单解析单元测试：只识别学号/姓名/学院，不推断学院。 */
class StudentRosterParserTest {

    private final DataFormatter formatter = new DataFormatter(Locale.CHINA);

    @Test
    void 识别学号姓名与学院列() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("名单");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("学号");
            header.createCell(1).setCellValue("姓名");
            header.createCell(2).setCellValue("学院");
            Row first = sheet.createRow(1);
            first.createCell(0).setCellValue("2024000000");
            first.createCell(1).setCellValue("张三");
            first.createCell(2).setCellValue("软件学院");
            Row second = sheet.createRow(2);
            second.createCell(0).setCellValue("2024000001");
            second.createCell(1).setCellValue("李四");

            StudentRosterParser.SheetResult result = StudentRosterParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(2, result.rows().size());
            assertEquals("2024000000", result.rows().get(0).candidate().studentNo());
            assertEquals("张三", result.rows().get(0).candidate().displayName());
            assertEquals("软件学院", result.rows().get(0).candidate().collegeName());
            assertNull(result.rows().get(1).candidate().collegeName());
            assertEquals("STUDENT_ROSTER", result.rows().get(0).candidateType());
        }
    }

    @Test
    void 缺少姓名列时不识别为学生名单() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("名单");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("学号");
            header.createCell(1).setCellValue("学院");
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("2024000000");
            row.createCell(1).setCellValue("软件学院");

            assertNull(StudentRosterParser.detect(sheet, formatter));
        }
    }

    @Test
    void 只有表头没有数据行时返回空() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("名单");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("学号");
            header.createCell(1).setCellValue("姓名");

            assertNull(StudentRosterParser.detect(sheet, formatter));
        }
    }
}
