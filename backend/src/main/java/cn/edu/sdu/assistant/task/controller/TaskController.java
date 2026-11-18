package cn.edu.sdu.assistant.task.controller;

import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.task.entity.TodoTask;
import cn.edu.sdu.assistant.task.mapper.TodoTaskMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TodoTaskMapper mapper;

    @GetMapping
    public ApiResponse<List<TodoTask>> list() {
        return ApiResponse.ok(mapper.selectList(Wrappers.<TodoTask>lambdaQuery()
                .eq(TodoTask::getUserId, UserContext.requireUserId())
                .orderByAsc(TodoTask::getDueAt)));
    }

    @PostMapping
    public ApiResponse<TodoTask> create(@RequestBody TodoTask task) {
        task.setId(null);
        task.setUserId(UserContext.requireUserId());
        mapper.insert(task);
        return ApiResponse.ok(task);
    }

    /** 编辑待办：支持修改标题、说明、优先级、状态、截止时间与提醒时间 */
    @PutMapping("/{id}")
    public ApiResponse<TodoTask> update(@PathVariable Long id, @RequestBody TodoTask task) {
        TodoTask existing = requireOwned(id);
        boolean remindChanged = task.getRemindAt() != null && !task.getRemindAt().equals(existing.getRemindAt());
        if (task.getTitle() != null) existing.setTitle(task.getTitle());
        if (task.getDescription() != null) existing.setDescription(task.getDescription());
        if (task.getPriority() != null) existing.setPriority(task.getPriority());
        if (task.getStatus() != null) existing.setStatus(task.getStatus());
        if (task.getDueAt() != null) existing.setDueAt(task.getDueAt());
        if (task.getRemindAt() != null) existing.setRemindAt(task.getRemindAt());
        mapper.updateById(existing);
        // 提醒时间变化后重置推送标记，使新提醒可以再次触发
        if (remindChanged) {
            mapper.update(null, Wrappers.<TodoTask>lambdaUpdate()
                    .eq(TodoTask::getId, id)
                    .set(TodoTask::getReminderSentAt, null));
        }
        return ApiResponse.ok(existing);
    }

    private TodoTask requireOwned(Long id) {
        TodoTask task = mapper.selectById(id);
        if (task == null || !UserContext.requireUserId().equals(task.getUserId())) {
            throw new BusinessException("待办不存在或无权访问");
        }
        return task;
    }
}
