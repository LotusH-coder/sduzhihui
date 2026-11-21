package cn.edu.sdu.assistant.importer;

import cn.edu.sdu.assistant.importer.dto.CourseScheduleCandidate;
import cn.edu.sdu.assistant.importer.service.ImageScheduleTextParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 图片 OCR 文本结构化单元测试：覆盖单行/多行模式、混合、信息不足回退等场景。 */
class ImageScheduleTextParserTest {

    private static final String SEMESTER = "2025-2026-1";

    @Test
    void 空文本返回空列表() {
        assertTrue(ImageScheduleTextParser.tryParse("", SEMESTER).isEmpty());
        assertTrue(ImageScheduleTextParser.tryParse(null, SEMESTER).isEmpty());
        assertTrue(ImageScheduleTextParser.tryParse("   \n  \n  ", SEMESTER).isEmpty());
    }

    @Test
    void 没有weekday行的文本返回空列表() {
        String text = """
                大学物理 李明 知新楼203 1-16周
                程序设计 王芳 机房205 2-16周
                """;
        assertTrue(ImageScheduleTextParser.tryParse(text, SEMESTER).isEmpty());
    }

    @Test
    void 模式A每行一门课() {
        String text = """
                星期一 大学物理 李明 知新楼203 1-16周
                星期二 程序设计 王芳 机房205 2-16周
                """;
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);

        assertEquals(2, result.size());

        CourseScheduleCandidate first = result.get(0);
        assertEquals(1, first.weekday());
        assertEquals("大学物理", first.courseName());
        assertEquals("李明", first.teachers());
        assertEquals("知新楼203", first.location());
        assertEquals("1-16周", first.weeks());

        CourseScheduleCandidate second = result.get(1);
        assertEquals(2, second.weekday());
        assertEquals("程序设计", second.courseName());
        assertEquals("王芳", second.teachers());
    }

    @Test
    void 模式B每门课占多行() {
        String text = """
                星期一
                大学物理
                李明
                知新楼203
                1-16周
                星期二
                程序设计
                王芳
                机房205
                2-16周
                """;
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);

        assertEquals(2, result.size());
        assertEquals(1, result.get(0).weekday());
        assertEquals("大学物理", result.get(0).courseName());
        assertEquals("李明", result.get(0).teachers());
        assertEquals("知新楼203", result.get(0).location());
        assertEquals(2, result.get(1).weekday());
        assertEquals("程序设计", result.get(1).courseName());
    }

    @Test
    void 模式A与模式B混合也能识别() {
        String text = """
                星期一 大学物理 李明 知新楼203 1-16周
                星期二
                程序设计
                王芳
                机房205
                2-16周
                """;
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);

        assertEquals(2, result.size());
        assertEquals(1, result.get(0).weekday());
        assertEquals("大学物理", result.get(0).courseName());
        assertEquals(2, result.get(1).weekday());
        assertEquals("程序设计", result.get(1).courseName());
    }

    @Test
    void 课程信息块只有课程名时识别失败跳过() {
        String text = """
                星期一
                大学物理
                星期二
                程序设计
                王芳
                机房205
                2-16周
                """;
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);

        // 星期一块只有课程名（信息不足）应跳过；星期块二完整应识别
        assertEquals(1, result.size());
        assertEquals(2, result.getFirst().weekday());
        assertEquals("程序设计", result.getFirst().courseName());
    }

    @Test
    void 星期块首行就是教师时放弃该块() {
        // 课程名缺失（块首行直接是教师），识别失败应跳过
        String text = """
                星期一
                李明
                知新楼203
                1-16周
                """;
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);
        assertTrue(result.isEmpty());
    }

    @Test
    void 英文weekday也能识别() {
        String text = """
                Monday 大学物理 李明 知新楼203 1-16周
                Friday 大学英语 王芳 知新楼305 1-16周
                """;
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);

        assertEquals(2, result.size());
        assertEquals(1, result.get(0).weekday());
        assertEquals(5, result.get(1).weekday());
    }

    @Test
    void 双周课程的weekType被正确识别() {
        String text = "星期一 大学物理 李明 知新楼203 双周";
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);

        assertEquals(1, result.size());
        assertEquals("EVEN", result.getFirst().weekType());
    }

    @Test
    void 表头学期说明等非weekday行被忽略() {
        String text = """
                2025-2026学年 第1学期 学生课表
                学院：软件学院
                星期一 大学物理 李明 知新楼203 1-16周
                """;
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);

        assertEquals(1, result.size());
        assertEquals(1, result.getFirst().weekday());
        assertEquals("大学物理", result.getFirst().courseName());
    }

    @Test
    void 星期块间穿插空行也能正确分割() {
        String text = """
                星期一
                大学物理
                李明
                知新楼203
                1-16周

                星期二
                程序设计
                王芳
                机房205
                2-16周
                """;
        List<CourseScheduleCandidate> result = ImageScheduleTextParser.tryParse(text, SEMESTER);

        assertEquals(2, result.size());
        assertEquals(1, result.get(0).weekday());
        assertEquals(2, result.get(1).weekday());
    }

    @Test
    void 学期从文本中的标准写法识别() {
        assertEquals("2025-2026-1", ImageScheduleTextParser.detectSemester(
                "2025-2026-1 学期课表", java.time.LocalDate.of(2026, 11, 21)));
    }

    @Test
    void 学期从学年学期中文写法识别() {
        assertEquals("2025-2026-2", ImageScheduleTextParser.detectSemester(
                "2025-2026学年第二学期", java.time.LocalDate.of(2026, 11, 21)));
    }

    @Test
    void 学期无法识别时按当前日期推算() {
        // 11 月属于秋季学期（第 1 学期）
        assertEquals("2026-2027-1", ImageScheduleTextParser.detectSemester(
                "学生课表", java.time.LocalDate.of(2026, 11, 21)));
        // 1 月仍属于上一学年秋季学期
        assertEquals("2025-2026-1", ImageScheduleTextParser.detectSemester(
                null, java.time.LocalDate.of(2026, 1, 15)));
        // 3 月属于春季学期（第 2 学期）
        assertEquals("2025-2026-2", ImageScheduleTextParser.detectSemester(
                "", java.time.LocalDate.of(2026, 3, 1)));
    }
}
