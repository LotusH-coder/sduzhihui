package cn.edu.sdu.assistant.importer;

import cn.edu.sdu.assistant.importer.dto.CourseScheduleCandidate;
import cn.edu.sdu.assistant.importer.service.GridScheduleParser;
import cn.edu.sdu.assistant.importer.service.ScheduleTableParser;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 网格课表解析单元测试：构造内存中的网格表，验证识别、详情解析与合并单元格去重。 */
class GridScheduleParserTest {

    private final DataFormatter formatter = new DataFormatter(Locale.CHINA);

    @Test
    void 识别网格课表并解析课程教师地点与周次() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("学生课表");
            sheet.createRow(0).createCell(0).setCellValue("2026-2027学年 第1学期 学生课表");
            writeHeader(sheet, 1);
            Row first = sheet.createRow(2);
            first.createCell(0).setCellValue("第1节\n08:00-08:50");
            first.createCell(1).setCellValue("大学物理\n李明\n中心校区知新楼B座203\n1-16周");
            first.createCell(2).setCellValue("程序设计基础\n王芳\n机房205\n2-16周");
            Row second = sheet.createRow(3);
            second.createCell(0).setCellValue("第2节\n09:00-09:50");
            // 周一课程跨两节合并，只在首个单元格生成候选
            sheet.addMergedRegion(new CellRangeAddress(2, 3, 1, 1));

            ScheduleTableParser.SheetResult result = GridScheduleParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals("COURSE_SCHEDULE", result.tableType());
            assertEquals("2026-2027-1", result.semester());
            assertEquals(2, result.rows().size());

            CourseScheduleCandidate monday = result.rows().stream()
                    .map(ScheduleTableParser.ParsedRow::candidate)
                    .filter(item -> item.weekday() == 1).findFirst().orElseThrow();
            assertEquals("大学物理", monday.courseName());
            assertEquals("李明", monday.teachers());
            assertEquals("中心校区知新楼B座203", monday.location());
            assertEquals("1-16周", monday.weeks());
            assertEquals("08:00", monday.startTime());
            assertEquals("08:50", monday.endTime());
            assertEquals("COURSE", monday.scheduleType());

            CourseScheduleCandidate tuesday = result.rows().stream()
                    .map(ScheduleTableParser.ParsedRow::candidate)
                    .filter(item -> item.weekday() == 2).findFirst().orElseThrow();
            assertEquals("程序设计基础", tuesday.courseName());
            assertEquals("王芳", tuesday.teachers());
            assertEquals("机房205", tuesday.location());
            assertEquals("PENDING", result.rows().stream()
                    .filter(row -> row.candidate().weekday() == 2).findFirst().orElseThrow().status());
        }
    }

    @Test
    void 缺少节次时间时标记为待补充() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("课表");
            writeHeader(sheet, 0);
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("第3节");
            row.createCell(2).setCellValue("线性代数\n赵强\nA101\n3-16周");

            ScheduleTableParser.SheetResult result = GridScheduleParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(1, result.rows().size());
            CourseScheduleCandidate candidate = result.rows().getFirst().candidate();
            assertEquals("线性代数", candidate.courseName());
            assertEquals("", candidate.startTime());
            assertEquals("NEEDS_REVIEW", result.rows().getFirst().status());
        }
    }

    @Test
    void 长表结构不会被误判为网格课表() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("课表");
            Row header = sheet.createRow(0);
            String[] headers = {"星期", "课程安排", "上课时间", "地点", "教师", "周次"};
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            Row row = sheet.createRow(1);
            String[] values = {"星期一", "大学物理", "08:00-09:40", "知新楼203", "李明", "1-16周"};
            for (int i = 0; i < values.length; i++) row.createCell(i).setCellValue(values[i]);

            assertNull(GridScheduleParser.detect(sheet, formatter));
            assertNotNull(ScheduleTableParser.detect(sheet, formatter));
        }
    }

    @Test
    void 合并单元格跨节次不会重复生成候选() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("学生课表");
            writeHeader(sheet, 0);
            Row first = sheet.createRow(1);
            first.createCell(0).setCellValue("第1-2节\n08:00-09:50");
            first.createCell(4).setCellValue("操作系统\n任国珍\n203-204\n5-16周");
            Row second = sheet.createRow(2);
            second.createCell(0).setCellValue("第3-4节\n10:10-12:00");
            sheet.addMergedRegion(new CellRangeAddress(1, 2, 4, 4));

            ScheduleTableParser.SheetResult result = GridScheduleParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(1, result.rows().size());
            assertTrue(result.rows().stream().anyMatch(row -> "操作系统".equals(row.candidate().courseName())));
            assertEquals("203-204", result.rows().getFirst().candidate().location());
        }
    }

    private void writeHeader(Sheet sheet, int rowIndex) {
        Row header = sheet.createRow(rowIndex);
        String[] headers = {"节次", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"};
        for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
    }

    /** 构造单课程单元格并返回解析出的 candidate，便于多教师场景复用。 */
    private CourseScheduleCandidate parseSingleCell(String cellContent) throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("学生课表");
            writeHeader(sheet, 0);
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("第1节\n08:00-08:50");
            row.createCell(1).setCellValue(cellContent);

            ScheduleTableParser.SheetResult result = GridScheduleParser.detect(sheet, formatter);
            assertNotNull(result);
            assertEquals(1, result.rows().size());
            return result.rows().getFirst().candidate();
        }
    }

    @Test
    void 多行独立教师会按英文逗号合并() throws Exception {
        CourseScheduleCandidate c = parseSingleCell("大学物理\n李明\n王芳\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明,王芳", c.teachers());
        assertEquals("大学物理", c.courseName());
    }

    @Test
    void 单行顿号分隔多教师合并() throws Exception {
        CourseScheduleCandidate c = parseSingleCell("大学物理\n李明、王芳\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明,王芳", c.teachers());
    }

    @Test
    void 单行中英文逗号分隔多教师合并() throws Exception {
        CourseScheduleCandidate english = parseSingleCell("大学物理\n李明,王芳\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明,王芳", english.teachers());

        CourseScheduleCandidate chinese = parseSingleCell("大学物理\n李明，王芳\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明,王芳", chinese.teachers());
    }

    @Test
    void 单行斜杠分隔多教师合并() throws Exception {
        CourseScheduleCandidate c = parseSingleCell("大学物理\n李明/王芳\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明,王芳", c.teachers());
    }

    @Test
    void 三位及以上教师也按顺序合并() throws Exception {
        CourseScheduleCandidate c = parseSingleCell("大学物理\n李明、王芳、张三\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明,王芳,张三", c.teachers());
    }

    @Test
    void 多行与单行分隔混合场景按顺序合并() throws Exception {
        CourseScheduleCandidate c = parseSingleCell("大学物理\n李明,王芳\n张三\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明,王芳,张三", c.teachers());
    }

    @Test
    void 单教师行为保持不变() throws Exception {
        CourseScheduleCandidate c = parseSingleCell("大学物理\n李明\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明", c.teachers());
    }

    @Test
    void 含老师教授后缀的多教师也能合并() throws Exception {
        CourseScheduleCandidate c = parseSingleCell("大学物理\n张老师、李老师\n中心校区知新楼B座203\n1-16周");
        assertEquals("张老师,李老师", c.teachers());
    }

    @Test
    void 班级行不会被误认为教师() throws Exception {
        CourseScheduleCandidate c = parseSingleCell("大学物理\n李明\n软件工程2024级1班\n中心校区知新楼B座203\n1-16周");
        assertEquals("李明", c.teachers());
        assertEquals("软件工程2024级1班", c.classNames());
    }

    @Test
    void 网格表头带时段后缀也能识别() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("学生课表");
            Row header = sheet.createRow(0);
            String[] headers = {"节次", "周一上午", "周一下午", "周二上午", "周三上午"};
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("第1节\n08:00-08:50");
            row.createCell(1).setCellValue("大学物理\n李明\n知新楼203\n1-16周");
            row.createCell(3).setCellValue("线性代数\n王芳\n知新楼305\n1-16周");

            ScheduleTableParser.SheetResult result = GridScheduleParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(2, result.rows().size());
            assertEquals(1, result.rows().get(0).candidate().weekday());
            assertEquals(2, result.rows().get(1).candidate().weekday());
        }
    }

    @Test
    void 网格表头英文也能识别() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("学生课表");
            Row header = sheet.createRow(0);
            String[] headers = {"节次", "Monday", "Tuesday", "Wed", "Thu", "Fri"};
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("第1节\n08:00-08:50");
            row.createCell(1).setCellValue("大学物理\n李明\n知新楼203\n1-16周");
            row.createCell(5).setCellValue("大学英语\n王芳\n知新楼305\n1-16周");

            ScheduleTableParser.SheetResult result = GridScheduleParser.detect(sheet, formatter);

            assertNotNull(result);
            assertEquals(2, result.rows().size());
            assertEquals(1, result.rows().get(0).candidate().weekday());
            assertEquals(5, result.rows().get(1).candidate().weekday());
        }
    }
}
