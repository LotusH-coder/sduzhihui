package cn.edu.sdu.assistant.importer;

import cn.edu.sdu.assistant.importer.service.ScheduleTableParser;
import cn.edu.sdu.assistant.importer.service.TableTypeDetector;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ScheduleTableParserTest {
    private final DataFormatter formatter = new DataFormatter(Locale.CHINA);

    @Test
    void parsesLabScheduleWithEveningSlot() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("实验课");
            row(sheet, 0, "2026-2027学年第一学期实验课安排表");
            row(sheet, 1, "星期", "时间", "机房", "实验课程安排");
            row(sheet, 2, "星期一", "18:00-22:00", "软件园校区实验楼3-201", "操作系统课程设计（双语），软件24.8班,第5-16周,张三");

            ScheduleTableParser.SheetResult result = ScheduleTableParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals("LAB_SCHEDULE", result.tableType());
            assertEquals("2026-2027-1", result.semester());
            assertEquals(1, result.rows().size());
            var parsed = result.rows().getFirst().candidate();
            assertEquals("操作系统课程设计（双语）", parsed.courseName());
            assertEquals(1, parsed.weekday());
            assertEquals("18:00", parsed.startTime());
            assertEquals("22:00", parsed.endTime());
            assertEquals("第5-16周", parsed.weeks());
            assertEquals("张三", parsed.teachers());
            assertEquals("LAB_CLASS", parsed.scheduleType());
            assertEquals("PENDING", result.rows().getFirst().status());
        }
    }

    @Test
    void marksRowsWithoutTimeForReview() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("课程");
            row(sheet, 0, "星期", "节次", "课程名称", "教师", "周次");
            row(sheet, 1, "周三", "3-4", "数据结构", "李四", "1-16周");
            ScheduleTableParser.SheetResult result = ScheduleTableParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals("COURSE_SCHEDULE", result.tableType());
            assertEquals("", result.rows().getFirst().candidate().startTime());
            assertEquals("NEEDS_REVIEW", result.rows().getFirst().status());
        }
    }

    @Test
    void ignoresGridTimetable() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("网格课表");
            row(sheet, 0, "节次", "星期一", "星期二");
            row(sheet, 1, "1-2", "高等数学", "大学英语");
            assertNull(ScheduleTableParser.detect(sheet, formatter));
        }
    }

    @Test
    void detectsAssessmentTable() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("综测");
            row(sheet, 0, "序号", "学号", "姓名", "大类", "活动名称", "基础分", "成果分");
            row(sheet, 1, "1", "20240001", "王五", "劳动素养-志愿服务", "校园清扫", "1", "0");
            assertEquals("ASSESSMENT", TableTypeDetector.detect(workbook, formatter));
        }
    }

    private void row(Sheet sheet, int index, String... values) {
        Row row = sheet.createRow(index);
        for (int i = 0; i < values.length; i++) row.createCell(i).setCellValue(values[i]);
    }

    @Test
    void 长表星期列带时段后缀也能识别weekday() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("课程");
            row(sheet, 0, "星期", "时间", "课程名称", "教师", "周次");
            row(sheet, 1, "周一上午", "08:00-09:40", "高等数学", "李明", "1-16周");
            row(sheet, 2, "星期三下午", "14:00-15:40", "线性代数", "王芳", "1-16周");

            ScheduleTableParser.SheetResult result = ScheduleTableParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(2, result.rows().size());
            assertEquals(1, result.rows().get(0).candidate().weekday());
            assertEquals(3, result.rows().get(1).candidate().weekday());
        }
    }

    @Test
    void 长表星期列带括号备注也能识别weekday() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("课程");
            row(sheet, 0, "星期", "时间", "课程名称", "教师", "周次");
            row(sheet, 1, "周二(实验)", "10:00-11:40", "大学物理实验", "张三", "1-16周");

            ScheduleTableParser.SheetResult result = ScheduleTableParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(2, result.rows().getFirst().candidate().weekday());
        }
    }

    @Test
    void 长表星期列英文也能识别weekday() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("课程");
            row(sheet, 0, "星期", "时间", "课程名称", "教师", "周次");
            row(sheet, 1, "Monday", "08:00-09:40", "高等数学", "李明", "1-16周");
            row(sheet, 2, "Fri", "14:00-15:40", "大学英语", "王芳", "1-16周");

            ScheduleTableParser.SheetResult result = ScheduleTableParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(1, result.rows().get(0).candidate().weekday());
            assertEquals(5, result.rows().get(1).candidate().weekday());
        }
    }

    @Test
    void 长表星期列空白字符换行也能识别weekday() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("课程");
            row(sheet, 0, "星期", "时间", "课程名称", "教师", "周次");
            row(sheet, 1, " 星期四\n上午 ", "08:00-09:40", "高等数学", "李明", "1-16周");

            ScheduleTableParser.SheetResult result = ScheduleTableParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(4, result.rows().getFirst().candidate().weekday());
        }
    }
}
