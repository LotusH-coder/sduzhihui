package cn.edu.sdu.assistant.semester.controller;
import cn.edu.sdu.assistant.common.exception.BusinessException; import cn.edu.sdu.assistant.common.model.ApiResponse; import cn.edu.sdu.assistant.semester.entity.Semester; import cn.edu.sdu.assistant.semester.mapper.SemesterMapper; import com.baomidou.mybatisplus.core.toolkit.Wrappers; import lombok.RequiredArgsConstructor; import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/semesters") @RequiredArgsConstructor
public class SemesterController {
 private final SemesterMapper semesters;
 @GetMapping public ApiResponse<List<Semester>> list(){return ApiResponse.ok(semesters.selectList(Wrappers.<Semester>lambdaQuery().orderByDesc(Semester::getAcademicYear).orderByDesc(Semester::getTerm)));}
 @GetMapping("/current") public ApiResponse<Semester> current(){Semester s=semesters.selectOne(Wrappers.<Semester>lambdaQuery().eq(Semester::getCurrentFlag,1).last("LIMIT 1"));if(s==null)throw new BusinessException("尚未配置当前学期");return ApiResponse.ok(s);}
}
