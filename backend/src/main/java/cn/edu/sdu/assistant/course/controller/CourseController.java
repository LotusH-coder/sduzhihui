package cn.edu.sdu.assistant.course.controller;
import cn.edu.sdu.assistant.common.exception.BusinessException; import cn.edu.sdu.assistant.common.model.ApiResponse; import cn.edu.sdu.assistant.common.security.UserContext; import cn.edu.sdu.assistant.course.entity.*; import cn.edu.sdu.assistant.course.mapper.*; import com.baomidou.mybatisplus.core.toolkit.Wrappers; import lombok.RequiredArgsConstructor; import org.springframework.web.bind.annotation.*; import java.util.List;
@RestController @RequestMapping("/courses") @RequiredArgsConstructor
public class CourseController { private final CourseMapper courses; private final CourseScheduleMapper schedules;
 @GetMapping public ApiResponse<List<Course>> list(){return ApiResponse.ok(courses.selectList(Wrappers.<Course>lambdaQuery().eq(Course::getUserId,UserContext.requireUserId()).orderByDesc(Course::getCreatedAt)));}
 @PostMapping public ApiResponse<Course> create(@RequestBody Course course){course.setId(null);course.setUserId(UserContext.requireUserId());courses.insert(course);return ApiResponse.ok(course);}
 @PutMapping("/{id}") public ApiResponse<Course> update(@PathVariable Long id,@RequestBody Course input){Course course=requireOwned(id);course.setCourseName(input.getCourseName());course.setCourseCode(input.getCourseCode());course.setTeacher(input.getTeacher());course.setSemester(input.getSemester());course.setCredit(input.getCredit());courses.updateById(course);return ApiResponse.ok(course);}
 @GetMapping("/{id}/schedules") public ApiResponse<List<CourseSchedule>> schedules(@PathVariable Long id){requireOwned(id);return ApiResponse.ok(schedules.selectList(Wrappers.<CourseSchedule>lambdaQuery().eq(CourseSchedule::getCourseId,id)));}
 @PostMapping("/{id}/schedules") public ApiResponse<CourseSchedule> schedule(@PathVariable Long id,@RequestBody CourseSchedule schedule){requireOwned(id);schedule.setId(null);schedule.setCourseId(id);schedules.insert(schedule);return ApiResponse.ok(schedule);}
 private Course requireOwned(Long id){Course c=courses.selectById(id);if(c==null||!UserContext.requireUserId().equals(c.getUserId()))throw new BusinessException("课程不存在或无权访问");return c;}
}

