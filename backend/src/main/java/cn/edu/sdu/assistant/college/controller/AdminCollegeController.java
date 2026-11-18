package cn.edu.sdu.assistant.college.controller;

import cn.edu.sdu.assistant.college.dto.CollegeRequest;
import cn.edu.sdu.assistant.college.dto.CollegeUpdateRequest;
import cn.edu.sdu.assistant.college.dto.CollegeView;
import cn.edu.sdu.assistant.college.dto.ReviewerCollegeView;
import cn.edu.sdu.assistant.college.dto.StudentCollegeRequest;
import cn.edu.sdu.assistant.college.dto.StudentCollegeView;
import cn.edu.sdu.assistant.college.dto.UserCollegeRequest;
import cn.edu.sdu.assistant.college.service.CollegeService;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理端：学院字典、学生学院归属、审核员负责学院 */
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminCollegeController {
    private final CollegeService colleges;

    @GetMapping("/colleges")
    public ApiResponse<List<CollegeView>> list(@RequestParam(defaultValue = "false") boolean includeDisabled) {
        return ApiResponse.ok(colleges.views(includeDisabled));
    }

    @PostMapping("/colleges")
    public ApiResponse<CollegeView> create(@Valid @RequestBody CollegeRequest request) {
        return ApiResponse.ok(colleges.create(request));
    }

    @PutMapping("/colleges/{id}")
    public ApiResponse<CollegeView> update(@PathVariable Long id,
                                           @Valid @RequestBody CollegeUpdateRequest request) {
        return ApiResponse.ok(colleges.update(id, request));
    }

    @GetMapping("/students")
    public ApiResponse<List<StudentCollegeView>> students(@RequestParam(required = false) String keyword,
                                                          @RequestParam(required = false) Long collegeId) {
        return ApiResponse.ok(colleges.listStudents(keyword, collegeId));
    }

    @PutMapping("/students/{id}/college")
    public ApiResponse<StudentCollegeView> setStudentCollege(@PathVariable Long id,
                                                             @RequestBody StudentCollegeRequest request) {
        return ApiResponse.ok(colleges.setStudentCollege(id, request.collegeId()));
    }

    @GetMapping("/reviewers")
    public ApiResponse<List<ReviewerCollegeView>> reviewers() {
        return ApiResponse.ok(colleges.reviewers());
    }

    @GetMapping("/users/{id}/colleges")
    public ApiResponse<List<CollegeView>> userColleges(@PathVariable Long id) {
        return ApiResponse.ok(colleges.collegesOfReviewer(id).stream().map(CollegeView::of).toList());
    }

    @PutMapping("/users/{id}/colleges")
    public ApiResponse<List<CollegeView>> setUserColleges(@PathVariable Long id,
                                                          @RequestBody UserCollegeRequest request) {
        return ApiResponse.ok(colleges.setReviewerColleges(id, request.collegeIds()));
    }
}
