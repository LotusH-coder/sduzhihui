package cn.edu.sdu.assistant.importer;

import cn.edu.sdu.assistant.academic.dto.AcademicOverview;
import cn.edu.sdu.assistant.academic.entity.GradeRecord;
import cn.edu.sdu.assistant.academic.mapper.GradeRecordMapper;
import cn.edu.sdu.assistant.academic.service.AcademicService;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.course.entity.Course;
import cn.edu.sdu.assistant.course.entity.CourseSchedule;
import cn.edu.sdu.assistant.course.mapper.CourseMapper;
import cn.edu.sdu.assistant.course.mapper.CourseScheduleMapper;
import cn.edu.sdu.assistant.importer.dto.CourseScheduleCandidate;
import cn.edu.sdu.assistant.importer.dto.GradeCandidate;
import cn.edu.sdu.assistant.importer.entity.DataImportBatch;
import cn.edu.sdu.assistant.importer.entity.DataImportCandidate;
import cn.edu.sdu.assistant.importer.mapper.DataImportBatchMapper;
import cn.edu.sdu.assistant.importer.mapper.DataImportCandidateMapper;
import cn.edu.sdu.assistant.importer.service.ImportService;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 导入确认链路集成测试：真实读写数据库，测试事务结束后自动回滚。
 * 覆盖：课表候选确认写入课程与课表、成绩候选确认写入成绩单并保留来源附件，
 * 以及候选人类型/归属校验、必填与格式校验、重复确认拦截。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ImportConfirmIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> env("TEST_DB_URL",
                "jdbc:mysql://localhost:3306/sdu_assistant?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false"));
        registry.add("spring.datasource.username", () -> env("TEST_DB_USERNAME", "sdu"));
        registry.add("spring.datasource.password", () -> env("TEST_DB_PASSWORD", "sdu_dev_2026"));
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    @Autowired
    private ImportService service;
    @Autowired
    private DataImportBatchMapper batches;
    @Autowired
    private DataImportCandidateMapper candidates;
    @Autowired
    private CourseMapper courses;
    @Autowired
    private CourseScheduleMapper schedules;
    @Autowired
    private GradeRecordMapper grades;
    @Autowired
    private UserMapper users;
    @Autowired
    private AcademicService academic;

    private static final Long ATTACHMENT_ID = 987654321L;

    private Long studentId;
    private DataImportBatch batch;

    @BeforeEach
    void setUp() {
        studentId = insertUser("STUDENT");
        UserContext.set(studentId, "STUDENT");
        batch = insertBatch(studentId);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 确认课表候选会创建课程与课表并标记已确认() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "COURSE_SCHEDULE", "{}");

        CourseSchedule schedule = service.confirmSchedule(candidate.getId(), scheduleEdit("2025-2026-1"));

        assertNotNull(schedule.getId());
        assertEquals(1, schedule.getWeekday());
        assertEquals(LocalTime.of(8, 0), schedule.getStartTime());
        assertEquals(LocalTime.of(9, 40), schedule.getEndTime());
        assertEquals("1-16", schedule.getWeeks());
        assertEquals("COURSE", schedule.getScheduleType());
        assertEquals("理综楼101", schedule.getLocation());

        Course course = courses.selectById(schedule.getCourseId());
        assertNotNull(course);
        assertEquals(studentId, course.getUserId());
        assertEquals("数据结构", course.getCourseName());
        assertEquals("2025-2026-1", course.getSemester());
        assertEquals("张老师", course.getTeacher());
        assertEquals("CONFIRMED", candidates.selectById(candidate.getId()).getStatus());
    }

    @Test
    void 重复确认同一课表候选会被拒绝且不重复写入() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "COURSE_SCHEDULE", "{}");
        CourseSchedule schedule = service.confirmSchedule(candidate.getId(), scheduleEdit("2025-2026-1"));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmSchedule(candidate.getId(), scheduleEdit("2025-2026-1")));

        assertTrue(error.getMessage().contains("已经确认"));
        assertEquals(1L, schedules.selectCount(Wrappers.<CourseSchedule>lambdaQuery()
                .eq(CourseSchedule::getCourseId, schedule.getCourseId())).longValue());
    }

    @Test
    void 课表候选缺少星期或课程名称时拒绝写入() {
        DataImportCandidate candidate = insertCandidate(batch, "COURSE_SCHEDULE", "{}");
        CourseScheduleCandidate invalid = new CourseScheduleCandidate("2025-2026-1", null, "08:00", "09:40",
                "理综楼101", "数据结构", null, "1-16", "张老师", "COURSE", null);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmSchedule(candidate.getId(), invalid));

        assertTrue(error.getMessage().contains("课程名称和星期"));
        assertEquals("PENDING", candidates.selectById(candidate.getId()).getStatus());
        assertEquals(0L, courses.selectCount(Wrappers.<Course>lambdaQuery()
                .eq(Course::getUserId, studentId)).longValue());
    }

    @Test
    void 候选类型不匹配时不能走其他确认接口() {
        DataImportCandidate scheduleCandidate = insertCandidate(batch, "COURSE_SCHEDULE", "{}");
        DataImportCandidate gradeCandidate = insertCandidate(batch, "GRADE", "{}");

        BusinessException scheduleError = assertThrows(BusinessException.class,
                () -> service.confirmGrade(scheduleCandidate.getId(), gradeEdit()));
        assertTrue(scheduleError.getMessage().contains("不是成绩记录"));

        BusinessException gradeError = assertThrows(BusinessException.class,
                () -> service.confirmSchedule(gradeCandidate.getId(), scheduleEdit("2025-2026-1")));
        assertTrue(gradeError.getMessage().contains("不是课表记录"));
    }

    @Test
    void 不能确认他人的导入候选() {
        DataImportCandidate candidate = insertCandidate(batch, "COURSE_SCHEDULE", "{}");
        Long another = insertUser("STUDENT");
        UserContext.set(another, "STUDENT");

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmSchedule(candidate.getId(), scheduleEdit("2025-2026-1")));

        assertTrue(error.getMessage().contains("导入记录不存在"));
        assertEquals("PENDING", candidates.selectById(candidate.getId()).getStatus());
    }

    @Test
    void 确认成绩会写入原始分数与绩点并关联来源附件() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "GRADE", "{}");

        GradeRecord grade = service.confirmGrade(candidate.getId(), gradeEdit());

        assertNotNull(grade.getId());
        assertEquals(studentId, grade.getUserId());
        assertEquals("数据结构", grade.getCourseName());
        assertEquals("2025-2026-1", grade.getSemester());
        assertDecimalEquals("3", grade.getCredit());
        assertDecimalEquals("88", grade.getScore());
        assertDecimalEquals("3.5", grade.getGradePoint());
        assertEquals(Boolean.TRUE, grade.getPassed());
        assertEquals(Boolean.TRUE, grade.getIncludedInGpa());
        assertEquals(Boolean.TRUE, grade.getConfirmed());
        assertEquals(ATTACHMENT_ID, grade.getSourceAttachmentId());
        assertEquals("CONFIRMED", candidates.selectById(candidate.getId()).getStatus());
    }

    @Test
    void 成绩候选缺少通过状态或格式非法时拒绝写入() {
        DataImportCandidate candidate = insertCandidate(batch, "GRADE", "{}");

        BusinessException missingPassed = assertThrows(BusinessException.class, () -> service.confirmGrade(
                candidate.getId(), new GradeCandidate("CS101", "数据结构", "2025-2026-1",
                        new BigDecimal("3"), new BigDecimal("88"), new BigDecimal("3.5"), null, true)));
        assertTrue(missingPassed.getMessage().contains("是否通过"));

        BusinessException badSemester = assertThrows(BusinessException.class, () -> service.confirmGrade(
                candidate.getId(), new GradeCandidate("CS101", "数据结构", "2025-2026-3",
                        new BigDecimal("3"), new BigDecimal("88"), new BigDecimal("3.5"), true, true)));
        assertTrue(badSemester.getMessage().contains("学期格式"));

        BusinessException badScore = assertThrows(BusinessException.class, () -> service.confirmGrade(
                candidate.getId(), new GradeCandidate("CS101", "数据结构", "2025-2026-1",
                        new BigDecimal("3"), new BigDecimal("101"), new BigDecimal("3.5"), true, true)));
        assertTrue(badScore.getMessage().contains("0-100"));

        BusinessException badCredit = assertThrows(BusinessException.class, () -> service.confirmGrade(
                candidate.getId(), new GradeCandidate("CS101", "数据结构", "2025-2026-1",
                        BigDecimal.ZERO, new BigDecimal("88"), new BigDecimal("3.5"), true, true)));
        assertTrue(badCredit.getMessage().contains("大于 0"));

        assertEquals("PENDING", candidates.selectById(candidate.getId()).getStatus());
        assertEquals(0L, grades.selectCount(Wrappers.<GradeRecord>lambdaQuery()
                .eq(GradeRecord::getUserId, studentId)).longValue());
    }

    @Test
    void 重复确认同一成绩候选会被拒绝且只写入一条成绩() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "GRADE", "{}");
        service.confirmGrade(candidate.getId(), gradeEdit());

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmGrade(candidate.getId(), gradeEdit()));

        assertTrue(error.getMessage().contains("已经确认"));
        assertEquals(1L, grades.selectCount(Wrappers.<GradeRecord>lambdaQuery()
                .eq(GradeRecord::getUserId, studentId)).longValue());
    }

    private CourseScheduleCandidate scheduleEdit(String semester) {
        return new CourseScheduleCandidate(semester, 1, "08:00", "09:40", "理综楼101",
                "数据结构", "软件工程2024级1班", "1-16", "张老师", "COURSE", null);
    }

    private GradeCandidate gradeEdit() {
        return new GradeCandidate("CS101", "数据结构", "2025-2026-1",
                new BigDecimal("3"), new BigDecimal("88"), new BigDecimal("3.5"), true, true);
    }

    private DataImportBatch insertBatch(Long userId) {
        DataImportBatch entity = new DataImportBatch();
        entity.setUserId(userId);
        entity.setAttachmentId(ATTACHMENT_ID);
        entity.setImportType("AUTO");
        entity.setDetectedType("COURSE_SCHEDULE");
        entity.setFileName("import-confirm-test.xlsx");
        entity.setStatus("PENDING_CONFIRMATION");
        entity.setTotalRows(1);
        entity.setValidRows(1);
        batches.insert(entity);
        return entity;
    }

    private DataImportCandidate insertCandidate(DataImportBatch owner, String type, String parsedJson) {
        DataImportCandidate entity = new DataImportCandidate();
        entity.setBatchId(owner.getId());
        entity.setUserId(owner.getUserId());
        entity.setRowNo(1);
        entity.setSourceSheet("Sheet1");
        entity.setCandidateType(type);
        entity.setRawJson("{}");
        entity.setParsedJson(parsedJson);
        entity.setStatus("PENDING");
        candidates.insert(entity);
        return entity;
    }

    private Long insertUser(String role) {
        User user = new User();
        user.setStudentNo("T" + System.nanoTime() + ThreadLocalRandom.current().nextInt(100, 999));
        user.setPasswordHash("$2a$10$integrationtestplaceholderhashvaluexxxxxxxxxxxxxxxxxxxxx");
        user.setDisplayName("集成测试" + role);
        user.setRole(role);
        user.setStatus("ACTIVE");
        users.insert(user);
        return user.getId();
    }

    private void assertDecimalEquals(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, actual.compareTo(new BigDecimal(expected)),
                "期望 " + expected + "，实际 " + actual);
    }

    // ===================== 以下为完整链路扩展测试 =====================

    @Test
    void 确认课表候选时weekType单周双周正确写入() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "COURSE_SCHEDULE", "{}");

        // 使用 12 参数构造器显式指定 weekType=ODD（单周）
        CourseScheduleCandidate oddEdit = new CourseScheduleCandidate(
                "2025-2026-1", 2, "10:00", "11:40", "理综楼202",
                "高等数学", "数学2024级", "1-15周", "ODD", "李老师",
                "COURSE", null);

        CourseSchedule schedule = service.confirmSchedule(candidate.getId(), oddEdit);

        assertNotNull(schedule.getId());
        assertEquals("ODD", schedule.getWeekType());
        assertEquals(2, schedule.getWeekday());
        assertEquals("高等数学", courses.selectById(schedule.getCourseId()).getCourseName());
    }

    @Test
    void 确认课表候选weekTypeUNKNOWN时默认ALL() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "COURSE_SCHEDULE", "{}");

        // weekType=UNKNOWN，confirm 时应转为 ALL
        CourseScheduleCandidate unknownEdit = new CourseScheduleCandidate(
                "2025-2026-1", 3, "14:00", "15:40", "实验楼A301",
                "大学物理实验", "物理2024级", "1-16周", "UNKNOWN", "王老师",
                "LAB_SCHEDULE", null);

        CourseSchedule schedule = service.confirmSchedule(candidate.getId(), unknownEdit);

        assertEquals("ALL", schedule.getWeekType());
        assertEquals("LAB_SCHEDULE", schedule.getScheduleType());
    }

    @Test
    void 确认成绩后通过AcademicService查询overview和grades完整链路() throws Exception {
        // 先确认两条成绩
        DataImportCandidate c1 = insertCandidate(batch, "GRADE", "{}");
        DataImportCandidate c2 = insertCandidate(batch, "GRADE", "{}");
        service.confirmGrade(c1.getId(), new GradeCandidate(
                "CS101", "数据结构", "2025-2026-1",
                new BigDecimal("3"), new BigDecimal("88"), new BigDecimal("3.5"), true, true));
        service.confirmGrade(c2.getId(), new GradeCandidate(
                "MA101", "高等数学", "2025-2026-1",
                new BigDecimal("4"), new BigDecimal("92"), new BigDecimal("4.0"), true, true));

        // 通过 AcademicService 查询完整链路
        java.util.List<GradeRecord> gradeList = academic.grades();
        assertNotNull(gradeList);
        assertEquals(2, gradeList.size());

        AcademicOverview overview = academic.overview();
        assertNotNull(overview);
        // 已获得学分 = 3 + 4 = 7
        assertNotNull(overview.earnedCredits());
        assertDecimalEquals("7", overview.earnedCredits());
        // 加权绩点应在合理范围内
        assertNotNull(overview.weightedGradePoint());
        assertTrue(overview.weightedGradePoint().compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void 两个用户各自确认的数据互相隔离不可见() throws Exception {
        // 用户 A 确认一条课表和一条成绩
        DataImportCandidate aScheduleCand = insertCandidate(batch, "COURSE_SCHEDULE", "{}");
        service.confirmSchedule(aScheduleCand.getId(), scheduleEdit("2025-2026-1"));

        DataImportCandidate aGradeCand = insertCandidate(batch, "GRADE", "{}");
        service.confirmGrade(aGradeCand.getId(), gradeEdit());

        // 切换到用户 B
        Long userB = insertUser("STUDENT");
        UserContext.set(userB, "STUDENT");

        // 用户 B 的课程和成绩应该都是空的
        assertEquals(0L, courses.selectCount(Wrappers.<Course>lambdaQuery()
                .eq(Course::getUserId, userB)).longValue());
        assertEquals(0L, grades.selectCount(Wrappers.<GradeRecord>lambdaQuery()
                .eq(GradeRecord::getUserId, userB)).longValue());
        assertEquals(0L, academic.grades().size());

        // 用户 B 确认他人候选应被拒绝
        BusinessException denied = assertThrows(BusinessException.class,
                () -> service.confirmSchedule(aScheduleCand.getId(), scheduleEdit("2025-2026-1")));
        assertTrue(denied.getMessage().contains("导入记录不存在"));
    }
    // ===== 实验课导入用例（对应日程页「实验课」视图进入导入） =====

    /** 实验安排表的候选带 scheduleType=LAB_CLASS，确认后课表记录必须是实验课 */
    @Test
    void 确认实验课候选会写入LAB_CLASS类型() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "LAB_SCHEDULE", "{}");

        CourseSchedule schedule = service.confirmSchedule(candidate.getId(), labScheduleEdit("2025-2026-1"));

        assertEquals("LAB_CLASS", schedule.getScheduleType());
        assertEquals(1, schedule.getWeekday());
        assertEquals(LocalTime.of(8, 0), schedule.getStartTime());
        assertEquals(LocalTime.of(10, 0), schedule.getEndTime());
        assertEquals("203-204", schedule.getLocation());

        Course course = courses.selectById(schedule.getCourseId());
        assertNotNull(course);
        assertEquals("数据库系统课程设计", course.getCourseName());
        assertEquals(studentId, course.getUserId());

        assertEquals("CONFIRMED", candidates.selectById(candidate.getId()).getStatus());
    }

    /** 实验课与普通课程可以共存，且 scheduleType 各自独立 */
    @Test
    void 同一门课的普通课与实验课是两条独立排课() throws Exception {
        DataImportCandidate courseCand = insertCandidate(batch, "COURSE_SCHEDULE", "{}");
        DataImportCandidate labCand = insertCandidate(batch, "LAB_SCHEDULE", "{}");

        CourseSchedule normal = service.confirmSchedule(courseCand.getId(), scheduleEdit("2025-2026-1"));
        CourseSchedule lab = service.confirmSchedule(labCand.getId(), labScheduleEdit("2025-2026-1"));

        assertNotNull(normal.getId());
        assertNotNull(lab.getId());
        assertEquals("COURSE", normal.getScheduleType());
        assertEquals("LAB_CLASS", lab.getScheduleType());
        assertNotEquals(normal.getId(), lab.getId());
    }

    /** 实验课候选若前端传了 scheduleType=COURSE（旧数据/误传），以传入值为准，不静默改写 */
    @Test
    void 实验课候选传入COURSE时按传入值写入() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "LAB_SCHEDULE", "{}");

        CourseScheduleCandidate asCourse = new CourseScheduleCandidate("2025-2026-1", 2, "14:00", "15:50",
                "实验楼405", "计算机网络实验", "软件24.2班", "9-16周", "刘洋", "COURSE", null);
        CourseSchedule schedule = service.confirmSchedule(candidate.getId(), asCourse);

        assertEquals("COURSE", schedule.getScheduleType());
        assertEquals(2, schedule.getWeekday());
    }

    /** 实验课候选缺课程名或星期时拒绝写入，不产生脏数据 */
    @Test
    void 实验课候选缺少必填字段时拒绝写入() {
        DataImportCandidate noName = insertCandidate(batch, "LAB_SCHEDULE", "{}");
        CourseScheduleCandidate blank = new CourseScheduleCandidate("2025-2026-1", 1, "08:00", "10:00",
                "203-204", "  ", "", "1周", "闫中敏", "LAB_CLASS", null);
        BusinessException e1 = assertThrows(BusinessException.class,
                () -> service.confirmSchedule(noName.getId(), blank));
        assertTrue(e1.getMessage().contains("课程名称和星期"));

        DataImportCandidate noWeekday = insertCandidate(batch, "LAB_SCHEDULE", "{}");
        CourseScheduleCandidate noDay = new CourseScheduleCandidate("2025-2026-1", null, "08:00", "10:00",
                "203-204", "数据库系统课程设计", "", "1周", "闫中敏", "LAB_CLASS", null);
        BusinessException e2 = assertThrows(BusinessException.class,
                () -> service.confirmSchedule(noWeekday.getId(), noDay));
        assertTrue(e2.getMessage().contains("课程名称和星期"));
    }

    /** 同一实验课候选重复确认会被拒绝，不会重复写入课表 */
    @Test
    void 重复确认同一实验课候选会被拒绝() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "LAB_SCHEDULE", "{}");
        service.confirmSchedule(candidate.getId(), labScheduleEdit("2025-2026-1"));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmSchedule(candidate.getId(), labScheduleEdit("2025-2026-1")));
        assertTrue(error.getMessage().contains("已经确认"));
    }

    /** 实验课学期为空时兜底当前学期，避免写入后在周视图按学期查不到 */
    @Test
    void 实验课学期为空时兜底当前学期() throws Exception {
        DataImportCandidate candidate = insertCandidate(batch, "LAB_SCHEDULE", "{}");
        CourseScheduleCandidate noSemester = new CourseScheduleCandidate(null, 1, "08:00", "10:00",
                "203-204", "数据库系统课程设计", "", "1周", "闫中敏", "LAB_CLASS", null);

        CourseSchedule schedule = service.confirmSchedule(candidate.getId(), noSemester);

        Course course = courses.selectById(schedule.getCourseId());
        assertNotNull(course.getSemester());
        assertTrue(course.getSemester().matches("^\\d{4}-\\d{4}-[12]$"),
                "学期应兜底为 yyyy-yyyy-n 格式，实际=" + course.getSemester());
    }

    private CourseScheduleCandidate labScheduleEdit(String semester) {
        return new CourseScheduleCandidate(semester, 1, "08:00", "10:00", "203-204",
                "数据库系统课程设计", "软件24.1班,软件24.2班", "1周", "闫中敏,王诚梅", "LAB_CLASS", null);
    }
}
