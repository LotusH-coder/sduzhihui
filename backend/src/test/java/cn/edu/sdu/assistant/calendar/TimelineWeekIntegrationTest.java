package cn.edu.sdu.assistant.calendar;

import cn.edu.sdu.assistant.calendar.controller.TimelineController;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.course.entity.Course;
import cn.edu.sdu.assistant.course.entity.CourseSchedule;
import cn.edu.sdu.assistant.course.mapper.CourseMapper;
import cn.edu.sdu.assistant.course.mapper.CourseScheduleMapper;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 周课表时间线集成测试：真实读写数据库，测试事务结束后自动回滚。
 * 覆盖课程详情的教师、地点、开课周字段，以及按周过滤课程。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TimelineWeekIntegrationTest {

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
    private TimelineController controller;
    @Autowired
    private CourseMapper courses;
    @Autowired
    private CourseScheduleMapper schedules;
    @Autowired
    private UserMapper users;

    private Long studentId;

    @BeforeEach
    void setUp() {
        studentId = insertUser();
        UserContext.set(studentId, "STUDENT");
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 周课表返回教师地点与开课周() {
        insertCourseWithSchedule();

        var response = controller.week(LocalDate.of(2026, 9, 7), 4);

        assertEquals(1, response.data().size());
        var item = response.data().getFirst();
        assertEquals("人机交互技术", item.title());
        assertEquals("刘辉", item.teacher());
        assertEquals("实验楼405-406", item.location());
        assertEquals("3-5", item.weeks());
        assertEquals(2, item.weekday());
        assertEquals(LocalTime.of(14, 0), item.startAt().toLocalTime());
        assertEquals(LocalTime.of(15, 50), item.endAt().toLocalTime());
    }

    @Test
    void 未开课周不返回该课程() {
        insertCourseWithSchedule();

        var response = controller.week(LocalDate.of(2026, 10, 5), 6);

        assertTrue(response.data().isEmpty());
    }

    private void insertCourseWithSchedule() {
        Course course = new Course();
        course.setUserId(studentId);
        course.setCourseName("人机交互技术");
        course.setTeacher("刘辉");
        course.setSemester("2026-2027-1");
        courses.insert(course);

        CourseSchedule schedule = new CourseSchedule();
        schedule.setCourseId(course.getId());
        schedule.setWeekday(2);
        schedule.setStartTime(LocalTime.of(14, 0));
        schedule.setEndTime(LocalTime.of(15, 50));
        schedule.setLocation("实验楼405-406");
        schedule.setWeeks("3-5");
        schedule.setScheduleType("COURSE");
        schedules.insert(schedule);
    }

    private Long insertUser() {
        User user = new User();
        user.setStudentNo("T" + System.nanoTime() + ThreadLocalRandom.current().nextInt(100, 999));
        user.setPasswordHash("$2a$10$integrationtestplaceholderhashvaluexxxxxxxxxxxxxxxxxxxxx");
        user.setDisplayName("时间线测试");
        user.setRole("STUDENT");
        user.setStatus("ACTIVE");
        users.insert(user);
        return user.getId();
    }
}
