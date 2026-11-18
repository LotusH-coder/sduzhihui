package cn.edu.sdu.assistant.reminder.controller;

import cn.edu.sdu.assistant.calendar.entity.CalendarEvent;
import cn.edu.sdu.assistant.calendar.mapper.CalendarEventMapper;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.task.entity.TodoTask;
import cn.edu.sdu.assistant.task.mapper.TodoTaskMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 提醒查询：只返回当前用户未来 24 小时内需要提醒的待办与日程。
 * 不负责系统推送；前端在进入应用时拉取并展示，避免漏掉设置过的提醒。
 */
@RestController
@RequestMapping("/reminders")
@RequiredArgsConstructor
public class ReminderController {

    private static final int HORIZON_HOURS = 24;

    private final TodoTaskMapper todoMapper;
    private final CalendarEventMapper eventMapper;

    @GetMapping("/upcoming")
    public ApiResponse<Map<String, Object>> upcoming() {
        Long userId = UserContext.requireUserId();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime horizon = now.plusHours(HORIZON_HOURS);

        List<TodoTask> todos = todoMapper.selectList(Wrappers.<TodoTask>lambdaQuery()
                .eq(TodoTask::getUserId, userId)
                .isNotNull(TodoTask::getRemindAt)
                .le(TodoTask::getRemindAt, horizon)
                .ne(TodoTask::getStatus, "DONE")
                .orderByAsc(TodoTask::getRemindAt));

        // 提醒时刻 = 开始时间 - 提前分钟数；先取未来两天内的日程再按提醒时刻过滤
        List<CalendarEvent> events = eventMapper.selectList(Wrappers.<CalendarEvent>lambdaQuery()
                        .eq(CalendarEvent::getUserId, userId)
                        .isNotNull(CalendarEvent::getRemindMinutes)
                        .ge(CalendarEvent::getStartAt, now)
                        .le(CalendarEvent::getStartAt, now.plusDays(2))
                        .orderByAsc(CalendarEvent::getStartAt))
                .stream()
                .filter(event -> !event.getStartAt().minusMinutes(event.getRemindMinutes()).isAfter(horizon))
                .toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("todos", todos);
        out.put("events", events);
        out.put("generatedAt", now);
        return ApiResponse.ok(out);
    }
}
