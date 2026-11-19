package cn.edu.sdu.assistant.reminder.service;

import cn.edu.sdu.assistant.calendar.entity.CalendarEvent;
import cn.edu.sdu.assistant.calendar.mapper.CalendarEventMapper;
import cn.edu.sdu.assistant.information.service.NotificationService;
import cn.edu.sdu.assistant.reminder.channel.ExternalPushOrchestrator;
import cn.edu.sdu.assistant.task.entity.TodoTask;
import cn.edu.sdu.assistant.task.mapper.TodoTaskMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 到点提醒推送：扫描已到提醒时间且尚未推送的待办与日程，生成站内通知。
 * 通过 reminder_sent_at 先“占用”再推送，保证同一提醒只生成一次通知；
 * 服务停机超过补推窗口（24 小时）的提醒不再补推，避免集中打扰。
 */
@Service
@RequiredArgsConstructor
public class ReminderPushService {

    private static final Duration CATCH_UP_WINDOW = Duration.ofHours(24);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final TodoTaskMapper todos;
    private final CalendarEventMapper events;
    private final NotificationService notifications;
    private final ExternalPushOrchestrator external;

    /** 推送当前已到点的提醒，返回本次生成的站内通知数量 */
    @Transactional
    public int pushDue(LocalDateTime now) {
        int pushed = 0;
        LocalDateTime earliest = now.minus(CATCH_UP_WINDOW);

        List<TodoTask> dueTodos = todos.selectList(Wrappers.<TodoTask>lambdaQuery()
                .isNotNull(TodoTask::getRemindAt)
                .ge(TodoTask::getRemindAt, earliest)
                .le(TodoTask::getRemindAt, now)
                .isNull(TodoTask::getReminderSentAt)
                .ne(TodoTask::getStatus, "DONE")
                .orderByAsc(TodoTask::getRemindAt));
        for (TodoTask todo : dueTodos) {
            if (!claimTodo(todo.getId(), now)) continue;
            String title = "待办提醒：" + todo.getTitle();
            String body = todoBody(todo);
            notifications.push(todo.getUserId(), "REMINDER", title, body, "TODO", todo.getId());
            external.push(todo.getUserId(), title, body);
            pushed++;
        }

        List<CalendarEvent> candidates = events.selectList(Wrappers.<CalendarEvent>lambdaQuery()
                .isNotNull(CalendarEvent::getRemindMinutes)
                .ge(CalendarEvent::getStartAt, earliest)
                .isNull(CalendarEvent::getReminderSentAt)
                .orderByAsc(CalendarEvent::getStartAt));
        for (CalendarEvent event : candidates) {
            // 提醒时刻 = 开始时间 - 提前分钟数；未到点、负数或超出补推窗口的跳过
            if (event.getRemindMinutes() < 0) continue;
            LocalDateTime remindAt = event.getStartAt().minusMinutes(event.getRemindMinutes());
            if (remindAt.isAfter(now) || remindAt.isBefore(earliest)) continue;
            if (!claimEvent(event.getId(), now)) continue;
            String title = "日程提醒：" + event.getTitle();
            String body = eventBody(event);
            notifications.push(event.getUserId(), "REMINDER", title, body, "CALENDAR", event.getId());
            external.push(event.getUserId(), title, body);
            pushed++;
        }
        return pushed;
    }

    private boolean claimTodo(Long id, LocalDateTime now) {
        TodoTask patch = new TodoTask();
        patch.setReminderSentAt(now);
        return todos.update(patch, Wrappers.<TodoTask>lambdaUpdate()
                .eq(TodoTask::getId, id)
                .isNull(TodoTask::getReminderSentAt)) > 0;
    }

    private boolean claimEvent(Long id, LocalDateTime now) {
        CalendarEvent patch = new CalendarEvent();
        patch.setReminderSentAt(now);
        return events.update(patch, Wrappers.<CalendarEvent>lambdaUpdate()
                .eq(CalendarEvent::getId, id)
                .isNull(CalendarEvent::getReminderSentAt)) > 0;
    }

    private String todoBody(TodoTask todo) {
        StringBuilder body = new StringBuilder("待办「").append(todo.getTitle()).append("」已到提醒时间");
        if (todo.getDueAt() != null) body.append("，截止 ").append(TIME_FORMAT.format(todo.getDueAt()));
        if (todo.getDescription() != null && !todo.getDescription().isBlank()) {
            body.append("：").append(todo.getDescription());
        }
        return body.toString();
    }

    private String eventBody(CalendarEvent event) {
        StringBuilder body = new StringBuilder("日程「").append(event.getTitle()).append("」将于 ")
                .append(TIME_FORMAT.format(event.getStartAt())).append(" 开始");
        if (event.getLocation() != null && !event.getLocation().isBlank()) {
            body.append("，地点：").append(event.getLocation());
        }
        return body.toString();
    }
}
