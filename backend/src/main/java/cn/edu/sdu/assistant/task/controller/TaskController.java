package cn.edu.sdu.assistant.task.controller;
import cn.edu.sdu.assistant.common.model.ApiResponse; import cn.edu.sdu.assistant.common.security.UserContext; import cn.edu.sdu.assistant.task.entity.TodoTask; import cn.edu.sdu.assistant.task.mapper.TodoTaskMapper; import com.baomidou.mybatisplus.core.toolkit.Wrappers; import lombok.RequiredArgsConstructor; import org.springframework.web.bind.annotation.*; import java.util.List;
@RestController @RequestMapping("/tasks") @RequiredArgsConstructor
public class TaskController { private final TodoTaskMapper mapper; @GetMapping public ApiResponse<List<TodoTask>> list(){return ApiResponse.ok(mapper.selectList(Wrappers.<TodoTask>lambdaQuery().eq(TodoTask::getUserId,UserContext.requireUserId()).orderByAsc(TodoTask::getDueAt)));} @PostMapping public ApiResponse<TodoTask> create(@RequestBody TodoTask task){task.setId(null);task.setUserId(UserContext.requireUserId());mapper.insert(task);return ApiResponse.ok(task);} }

