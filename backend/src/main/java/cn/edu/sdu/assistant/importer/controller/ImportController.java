package cn.edu.sdu.assistant.importer.controller;
import cn.edu.sdu.assistant.academic.entity.GradeRecord;
import cn.edu.sdu.assistant.college.dto.StudentCollegeRequest;
import cn.edu.sdu.assistant.college.dto.StudentCollegeView;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.course.entity.CourseSchedule;
import cn.edu.sdu.assistant.importer.dto.*;
import cn.edu.sdu.assistant.importer.service.ImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.Map;
@RestController @RequestMapping("/imports") @RequiredArgsConstructor
public class ImportController { private final ImportService service; @GetMapping("/capabilities") public ApiResponse<Map<String,Object>> capabilities(){return ApiResponse.ok(service.capabilities());} @PostMapping("/analyze") public ApiResponse<ImportBatchView> analyze(@RequestPart("file")MultipartFile file,@RequestParam(required=false)String importType){return ApiResponse.ok(service.analyze(file,importType));} @GetMapping("/batches/{id}") public ApiResponse<ImportBatchView> batch(@PathVariable Long id){return ApiResponse.ok(service.get(id));} @PostMapping("/candidates/{id}/confirm-schedule") public ApiResponse<CourseSchedule> confirm(@PathVariable Long id,@RequestBody(required=false)CourseScheduleCandidate edited)throws Exception{return ApiResponse.ok(service.confirmSchedule(id,edited));} @PostMapping("/candidates/{id}/confirm-grade") public ApiResponse<GradeRecord> confirmGrade(@PathVariable Long id,@RequestBody(required=false)GradeCandidate edited)throws Exception{return ApiResponse.ok(service.confirmGrade(id,edited));}
    /** 确认学生名单中的学院归属，仅管理员可用 */
    @PostMapping("/candidates/{id}/confirm-college") public ApiResponse<StudentCollegeView> confirmCollege(@PathVariable Long id,@RequestBody(required=false)StudentCollegeRequest request)throws Exception{return ApiResponse.ok(service.confirmStudentCollege(id,request==null?null:request.collegeId()));} }
