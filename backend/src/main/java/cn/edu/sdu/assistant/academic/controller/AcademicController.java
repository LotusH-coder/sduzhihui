package cn.edu.sdu.assistant.academic.controller;

import cn.edu.sdu.assistant.academic.dto.AcademicOverview;
import cn.edu.sdu.assistant.academic.dto.GradeRequest;
import cn.edu.sdu.assistant.academic.dto.PlanDetailView;
import cn.edu.sdu.assistant.academic.dto.PlanSelectionRequest;
import cn.edu.sdu.assistant.academic.entity.CurriculumPlan;
import cn.edu.sdu.assistant.academic.entity.GradeRecord;
import cn.edu.sdu.assistant.academic.service.AcademicService;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/academic")
@RequiredArgsConstructor
public class AcademicController {
    private final AcademicService service;

    @GetMapping("/plans")
    public ApiResponse<List<CurriculumPlan>> plans() {
        return ApiResponse.ok(service.plans());
    }

    @GetMapping("/plans/{id}")
    public ApiResponse<PlanDetailView> plan(@PathVariable Long id) {
        return ApiResponse.ok(service.plan(id));
    }

    @PutMapping("/plan")
    public ApiResponse<AcademicOverview> selectPlan(@Valid @RequestBody PlanSelectionRequest request) {
        return ApiResponse.ok(service.selectPlan(request.planId()));
    }

    @GetMapping("/overview")
    public ApiResponse<AcademicOverview> overview() {
        return ApiResponse.ok(service.overview());
    }

    @GetMapping("/grades")
    public ApiResponse<List<GradeRecord>> grades() {
        return ApiResponse.ok(service.grades());
    }

    @PostMapping("/grades")
    public ApiResponse<GradeRecord> createGrade(@Valid @RequestBody GradeRequest request) {
        return ApiResponse.ok(service.createGrade(request));
    }

    @PutMapping("/grades/{id}")
    public ApiResponse<GradeRecord> updateGrade(@PathVariable Long id, @Valid @RequestBody GradeRequest request) {
        return ApiResponse.ok(service.updateGrade(id, request));
    }

    @DeleteMapping("/grades/{id}")
    public ApiResponse<Void> deleteGrade(@PathVariable Long id) {
        service.deleteGrade(id);
        return ApiResponse.ok(null);
    }
}
