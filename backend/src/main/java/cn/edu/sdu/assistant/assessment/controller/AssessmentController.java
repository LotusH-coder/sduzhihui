package cn.edu.sdu.assistant.assessment.controller;

import cn.edu.sdu.assistant.assessment.dto.AssessmentAssignRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentAuditView;
import cn.edu.sdu.assistant.assessment.dto.AssessmentOverview;
import cn.edu.sdu.assistant.assessment.dto.AssessmentProfileRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentRecordRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewPendingItem;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewStats;
import cn.edu.sdu.assistant.assessment.dto.AssessmentRuleView;
import cn.edu.sdu.assistant.assessment.dto.AssessmentTransferRequest;
import cn.edu.sdu.assistant.assessment.dto.ReviewerOption;
import cn.edu.sdu.assistant.assessment.entity.AssessmentProfile;
import cn.edu.sdu.assistant.assessment.entity.AssessmentRecord;
import cn.edu.sdu.assistant.assessment.service.AssessmentService;
import cn.edu.sdu.assistant.college.dto.ReviewScopeView;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/assessment")
@RequiredArgsConstructor
public class AssessmentController {
    private final AssessmentService service;

    @GetMapping("/rules")
    public ApiResponse<AssessmentRuleView> rules(@RequestParam(required = false) String academicYear) {
        return ApiResponse.ok(service.rules(academicYear));
    }

    @GetMapping("/overview")
    public ApiResponse<AssessmentOverview> overview(@RequestParam(required = false) String academicYear) {
        return ApiResponse.ok(service.overview(academicYear));
    }

    @GetMapping("/profile")
    public ApiResponse<AssessmentProfile> profile(@RequestParam(required = false) String academicYear) {
        return ApiResponse.ok(service.profile(academicYear));
    }

    @PutMapping("/profile")
    public ApiResponse<AssessmentProfile> saveProfile(@Valid @RequestBody AssessmentProfileRequest request) {
        return ApiResponse.ok(service.saveProfile(request));
    }

    @GetMapping("/records")
    public ApiResponse<List<AssessmentRecord>> records(@RequestParam(required = false) String academicYear) {
        return ApiResponse.ok(service.records(academicYear));
    }

    @PostMapping("/records")
    public ApiResponse<AssessmentRecord> create(@Valid @RequestBody AssessmentRecordRequest request) {
        return ApiResponse.ok(service.createRecord(request));
    }

    @PutMapping("/records/{id}")
    public ApiResponse<AssessmentRecord> update(@PathVariable Long id,
                                                @Valid @RequestBody AssessmentRecordRequest request) {
        return ApiResponse.ok(service.updateRecord(id, request));
    }

    @DeleteMapping("/records/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.deleteRecord(id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/records/{id}/submit")
    public ApiResponse<AssessmentRecord> submit(@PathVariable Long id) {
        return ApiResponse.ok(service.submitRecord(id));
    }

    @PostMapping("/records/submit-all")
    public ApiResponse<Map<String, Object>> submitAll(@RequestParam(required = false) String academicYear) {
        return ApiResponse.ok(service.submitAll(academicYear));
    }

    /**
     * 学院审核节点：仅学院审核账号（REVIEWER）可操作，审核学生提交的记录。
     */
    @PostMapping("/records/{id}/review")
    public ApiResponse<AssessmentRecord> review(@PathVariable Long id,
                                                @Valid @RequestBody AssessmentReviewRequest request) {
        return ApiResponse.ok(service.reviewRecord(id, request));
    }

    /**
     * 学院审核台：当前审核账号负责学院的待审核记录（仅学院审核账号）。
     */
    @GetMapping("/review/pending")
    public ApiResponse<List<AssessmentReviewPendingItem>> reviewPending(@RequestParam(required = false) String academicYear) {
        return ApiResponse.ok(service.reviewPendingRecords(academicYear));
    }

    /** 学院审核台：当前审核账号负责的学院范围与未分配提示 */
    @GetMapping("/review/scope")
    public ApiResponse<ReviewScopeView> reviewScope() {
        return ApiResponse.ok(service.reviewScope());
    }

    /** 学院审核台：待审数量统计（按负责学院） */
    @GetMapping("/review/stats")
    public ApiResponse<AssessmentReviewStats> reviewStats() {
        return ApiResponse.ok(service.reviewStats());
    }

    /** 可转交/分配的审核员列表 */
    @GetMapping("/review/reviewers")
    public ApiResponse<List<ReviewerOption>> reviewReviewers() {
        return ApiResponse.ok(service.reviewReviewers());
    }

    /** 转交一条待审记录 */
    @PostMapping("/records/{id}/transfer")
    public ApiResponse<AssessmentRecord> transfer(@PathVariable Long id,
                                                  @Valid @RequestBody AssessmentTransferRequest request) {
        return ApiResponse.ok(service.transfer(id, request));
    }

    /** 批量分配待审记录 */
    @PostMapping("/review/assign")
    public ApiResponse<Map<String, Object>> assign(@Valid @RequestBody AssessmentAssignRequest request) {
        return ApiResponse.ok(service.assign(request));
    }

    /** 综测记录的提交与审核历史：本人或学院审核账号可查看 */
    @GetMapping("/records/{id}/history")
    public ApiResponse<List<AssessmentAuditView>> history(@PathVariable Long id) {
        return ApiResponse.ok(service.history(id));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String academicYear) {
        byte[] data = service.exportExcel(academicYear);
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String asciiName = "assessment-" + date + ".xlsx";
        String utf8Name = URLEncoder.encode("综测-" + date + ".xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + asciiName + "\"; filename*=UTF-8''" + utf8Name)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }
}
