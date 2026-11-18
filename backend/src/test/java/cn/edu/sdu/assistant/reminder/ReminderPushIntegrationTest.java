package cn.edu.sdu.assistant.reminder;

import cn.edu.sdu.assistant.calendar.controller.CalendarController;
import cn.edu.sdu.assistant.calendar.entity.CalendarEvent;
import cn.edu.sdu.assistant.calendar.mapper.CalendarEventMapper;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.information.entity.Notification;
import cn.edu.sdu.assistant.information.mapper.NotificationMapper;
import cn.edu.sdu.assistant.reminder.service.ReminderPushService;
import cn.edu.sdu.assistant.task.controller.TaskController;
import cn.edu.sdu.assistant.task.entity.TodoTask;
import cn.edu.sdu.assistant.task.mapper.TodoTaskMapper;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 到点提醒推送集成测试：真实读写数据库，测试事务结束后自动回滚。
 * 覆盖：到点待办/日程各推送一次站内通知、重复扫描不重复推送、
 * 已完成待办与未到点日程不推送、超出补推窗口不补推、修改提醒时间后重置推送标记。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ReminderPushIntegrationTest {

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
    private ReminderPushService pushService;
    @Autowired
    private TodoTaskMapper todos;
    @Autowired
    private CalendarEventMapper events;
    @Autowired
    private NotificationMapper notifications;
    @Autowired
    private UserMapper users;
    @Autowired
    private TaskController taskController;
    @Autowired
    private CalendarController calendarController;

    private Long studentId;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        studentId = insertUser();
        UserContext.set(studentId, "STUDENT");
        now = LocalDateTime.now().withNano(0);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 到点待办与日程各推送一次站内通知() {
        TodoTask todo = insertTodo(now.minusMinutes(1), "TODO");
        CalendarEvent event = insertEvent(now.plusMinutes(10), 15, "组会");

        assertEquals(2, pushService.pushDue(now));
        assertEquals(2L, countReminderNotifications());
        assertNotNull(todos.selectById(todo.getId()).getReminderSentAt());
        assertNotNull(events.selectById(event.getId()).getReminderSentAt());

        List<Notification> list = notifications.selectList(Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getUserId, studentId)
                .orderByAsc(Notification::getId));
        assertTrue(list.stream().anyMatch(item -> "TODO".equals(item.getBusinessType())
                && todo.getId().equals(item.getBusinessId()) && item.getTitle().contains("待办提醒")));
        assertTrue(list.stream().anyMatch(item -> "CALENDAR".equals(item.getBusinessType())
                && event.getId().equals(item.getBusinessId()) && item.getTitle().contains("日程提醒")));
    }

    @Test
    void 重复扫描不会重复推送() {
        insertTodo(now.minusMinutes(1), "TODO");

        assertEquals(1, pushService.pushDue(now));
        assertEquals(0, pushService.pushDue(now));
        assertEquals(1L, countReminderNotifications());
    }

    @Test
    void 已完成待办与未到提醒时间的日程不推送() {
        TodoTask done = insertTodo(now.minusMinutes(1), "DONE");
        CalendarEvent future = insertEvent(now.plusHours(3), 30, "未到点日程");

        assertEquals(0, pushService.pushDue(now));
        assertEquals(0L, countReminderNotifications());
        assertNull(todos.selectById(done.getId()).getReminderSentAt());
        assertNull(events.selectById(future.getId()).getReminderSentAt());
    }

    @Test
    void 超出补推窗口的提醒不再补推() {
        TodoTask staleTodo = insertTodo(now.minusHours(25), "TODO");
        // 开始时间仍在未来 24 小时内，但提前 48 小时提醒的时刻已早于补推窗口
        CalendarEvent staleEvent = insertEvent(now.plusHours(23), 48 * 60, "过期提醒日程");

        assertEquals(0, pushService.pushDue(now));
        assertEquals(0L, countReminderNotifications());
        assertNull(todos.selectById(staleTodo.getId()).getReminderSentAt());
        assertNull(events.selectById(staleEvent.getId()).getReminderSentAt());
    }

    @Test
    void 修改提醒时间会重置推送标记() {
        TodoTask todo = insertTodo(now.minusMinutes(1), "TODO");
        CalendarEvent event = insertEvent(now.plusMinutes(10), 15, "组会");
        pushService.pushDue(now);
        assertNotNull(todos.selectById(todo.getId()).getReminderSentAt());
        assertNotNull(events.selectById(event.getId()).getReminderSentAt());

        TodoTask todoPatch = new TodoTask();
        todoPatch.setRemindAt(now.plusHours(2));
        taskController.update(todo.getId(), todoPatch);
        assertNull(todos.selectById(todo.getId()).getReminderSentAt());

        CalendarEvent eventPatch = new CalendarEvent();
        eventPatch.setStartAt(now.plusDays(2));
        calendarController.update(event.getId(), eventPatch);
        assertNull(events.selectById(event.getId()).getReminderSentAt());
    }

    private long countReminderNotifications() {
        return notifications.selectCount(Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getUserId, studentId)
                .eq(Notification::getType, "REMINDER")).longValue();
    }

    private TodoTask insertTodo(LocalDateTime remindAt, String status) {
        TodoTask task = new TodoTask();
        task.setUserId(studentId);
        task.setTitle("集成测试待办");
        task.setPriority("MEDIUM");
        task.setStatus(status);
        task.setRemindAt(remindAt);
        task.setDueAt(remindAt.plusHours(1));
        todos.insert(task);
        return task;
    }

    private CalendarEvent insertEvent(LocalDateTime startAt, int remindMinutes, String title) {
        CalendarEvent event = new CalendarEvent();
        event.setUserId(studentId);
        event.setTitle(title);
        event.setEventType("PERSONAL");
        event.setStartAt(startAt);
        event.setRemindMinutes(remindMinutes);
        event.setConfirmed(1);
        events.insert(event);
        return event;
    }

    private Long insertUser() {
        User user = new User();
        user.setStudentNo("T" + System.nanoTime() + ThreadLocalRandom.current().nextInt(100, 999));
        user.setPasswordHash("$2a$10$integrationtestplaceholderhashvaluexxxxxxxxxxxxxxxxxxxxx");
        user.setDisplayName("提醒推送测试");
        user.setRole("STUDENT");
        user.setStatus("ACTIVE");
        users.insert(user);
        return user.getId();
    }
}
