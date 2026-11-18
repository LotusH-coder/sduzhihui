package cn.edu.sdu.assistant.calendar.controller;

import cn.edu.sdu.assistant.calendar.entity.CalendarEvent;
import cn.edu.sdu.assistant.calendar.mapper.CalendarEventMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.common.security.UserContext;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 日程事件 CRUD：手动创建/编辑/删除个人日程，也被信息中心 convert() 写入。
 * 周视图聚合由 TimelineController 负责。
 */
@RestController
@RequestMapping("/calendar/events")
@RequiredArgsConstructor
public class CalendarController {

    private final CalendarEventMapper mapper;

    @GetMapping
    public ApiResponse<List<CalendarEvent>> list(
            @RequestParam(required = false) LocalDateTime from,
            @RequestParam(required = false) LocalDateTime to,
            @RequestParam(required = false) String eventType) {
        Long userId = UserContext.requireUserId();
        var wrapper = Wrappers.<CalendarEvent>lambdaQuery()
                .eq(CalendarEvent::getUserId, userId);
        if (from != null) wrapper.ge(CalendarEvent::getStartAt, from);
        if (to != null) wrapper.lt(CalendarEvent::getStartAt, to);
        if (eventType != null && !eventType.isBlank()) wrapper.eq(CalendarEvent::getEventType, eventType);
        wrapper.orderByAsc(CalendarEvent::getStartAt);
        return ApiResponse.ok(mapper.selectList(wrapper));
    }

    @GetMapping("/upcoming")
    public ApiResponse<List<CalendarEvent>> upcoming() {
        Long userId = UserContext.requireUserId();
        return ApiResponse.ok(mapper.selectList(Wrappers.<CalendarEvent>lambdaQuery()
                .eq(CalendarEvent::getUserId, userId)
                .ge(CalendarEvent::getStartAt, LocalDateTime.now())
                .orderByAsc(CalendarEvent::getStartAt)
                .last("LIMIT 20")));
    }

    @GetMapping("/{id}")
    public ApiResponse<CalendarEvent> detail(@PathVariable Long id) {
        return ApiResponse.ok(requireOwned(id));
    }

    @PostMapping
    public ApiResponse<CalendarEvent> create(@RequestBody CalendarEvent event) {
        event.setId(null);
        event.setUserId(UserContext.requireUserId());
        if (event.getConfirmed() == null) event.setConfirmed(1);
        if (event.getStartAt() == null) throw new BusinessException("开始时间不能为空");
        mapper.insert(event);
        return ApiResponse.ok(event);
    }

    @PutMapping("/{id}")
    public ApiResponse<CalendarEvent> update(@PathVariable Long id, @RequestBody CalendarEvent event) {
        CalendarEvent existing = requireOwned(id);
        boolean remindChanged = (event.getRemindMinutes() != null
                && !event.getRemindMinutes().equals(existing.getRemindMinutes()))
                || (event.getStartAt() != null && !event.getStartAt().equals(existing.getStartAt()));
        if (event.getTitle() != null) existing.setTitle(event.getTitle());
        if (event.getEventType() != null) existing.setEventType(event.getEventType());
        if (event.getStartAt() != null) existing.setStartAt(event.getStartAt());
        if (event.getEndAt() != null) existing.setEndAt(event.getEndAt());
        if (event.getLocation() != null) existing.setLocation(event.getLocation());
        if (event.getConfirmed() != null) existing.setConfirmed(event.getConfirmed());
        if (event.getRemindMinutes() != null) existing.setRemindMinutes(event.getRemindMinutes());
        mapper.updateById(existing);
        // 开始时间或提醒分钟数变化后重置推送标记，使新提醒可以再次触发
        if (remindChanged) {
            mapper.update(null, Wrappers.<CalendarEvent>lambdaUpdate()
                    .eq(CalendarEvent::getId, id)
                    .set(CalendarEvent::getReminderSentAt, null));
        }
        return ApiResponse.ok(existing);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        CalendarEvent existing = requireOwned(id);
        // 只允许删除非系统源（COURSE/LAB_CLASS 由 schedule 自动生成，不允许删）
        if ("COURSE".equalsIgnoreCase(existing.getEventType()) || "LAB_CLASS".equalsIgnoreCase(existing.getEventType())) {
            throw new BusinessException("课程与实验课排程由课表导入管理，请到课程中心操作");
        }
        mapper.deleteById(existing);
        return ApiResponse.ok(null);
    }

    private CalendarEvent requireOwned(Long id) {
        CalendarEvent event = mapper.selectById(id);
        if (event == null || !UserContext.requireUserId().equals(event.getUserId())) {
            throw new BusinessException("日程不存在或无权访问");
        }
        return event;
    }
}
