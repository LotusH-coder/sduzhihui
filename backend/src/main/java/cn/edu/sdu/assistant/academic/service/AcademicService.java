package cn.edu.sdu.assistant.academic.service;

import cn.edu.sdu.assistant.academic.dto.AcademicCalculation;
import cn.edu.sdu.assistant.academic.dto.AcademicOverview;
import cn.edu.sdu.assistant.academic.dto.GradeRequest;
import cn.edu.sdu.assistant.academic.dto.PlanDetailView;
import cn.edu.sdu.assistant.academic.entity.CurriculumCourse;
import cn.edu.sdu.assistant.academic.entity.CurriculumPlan;
import cn.edu.sdu.assistant.academic.entity.CurriculumRequirement;
import cn.edu.sdu.assistant.academic.entity.GradeRecord;
import cn.edu.sdu.assistant.academic.entity.UserCurriculumPlan;
import cn.edu.sdu.assistant.academic.mapper.CurriculumCourseMapper;
import cn.edu.sdu.assistant.academic.mapper.CurriculumPlanMapper;
import cn.edu.sdu.assistant.academic.mapper.CurriculumRequirementMapper;
import cn.edu.sdu.assistant.academic.mapper.GradeRecordMapper;
import cn.edu.sdu.assistant.academic.mapper.UserCurriculumPlanMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AcademicService {
    private final CurriculumPlanMapper plans;
    private final CurriculumRequirementMapper requirements;
    private final CurriculumCourseMapper courses;
    private final UserCurriculumPlanMapper selections;
    private final GradeRecordMapper grades;

    public List<CurriculumPlan> plans() {
        return plans.selectList(Wrappers.<CurriculumPlan>lambdaQuery()
                .eq(CurriculumPlan::getConfirmed, true).orderByAsc(CurriculumPlan::getMajor));
    }

    public PlanDetailView plan(Long id) {
        CurriculumPlan plan = requireConfirmedPlan(id);
        return detail(plan);
    }

    public AcademicOverview overview() {
        Long userId = UserContext.requireUserId();
        PlanDetailView detail = selectedDetail(userId);
        AcademicCalculation calculation = AcademicCalculator.calculate(userGrades(userId),
                detail == null ? List.of() : detail.requirements());
        return AcademicOverview.of(detail, calculation);
    }

    @Transactional
    public AcademicOverview selectPlan(Long planId) {
        Long userId = UserContext.requireUserId();
        CurriculumPlan plan = requireConfirmedPlan(planId);
        UserCurriculumPlan selection = selections.selectById(userId);
        if (selection == null) {
            selection = new UserCurriculumPlan();
            selection.setUserId(userId);
            selection.setPlanId(planId);
            selection.setSelectedAt(LocalDateTime.now());
            selections.insert(selection);
        } else {
            selection.setPlanId(planId);
            selection.setSelectedAt(LocalDateTime.now());
            selections.updateById(selection);
        }
        remapClassifications(userId, plan.getId());
        return overview();
    }

    public List<GradeRecord> grades() {
        return userGrades(UserContext.requireUserId());
    }

    @Transactional
    public GradeRecord createGrade(GradeRequest request) {
        GradeRecord grade = new GradeRecord();
        grade.setUserId(UserContext.requireUserId());
        grade.setCreatedAt(LocalDateTime.now());
        apply(grade, request);
        grades.insert(grade);
        return grade;
    }

    @Transactional
    public GradeRecord updateGrade(Long id, GradeRequest request) {
        GradeRecord grade = requireOwnedGrade(id);
        apply(grade, request);
        grades.updateById(grade);
        return grade;
    }

    @Transactional
    public void deleteGrade(Long id) {
        grades.deleteById(requireOwnedGrade(id).getId());
    }

    private void apply(GradeRecord grade, GradeRequest request) {
        Long userId = UserContext.requireUserId();
        CurriculumPlan selectedPlan = selectedPlan(userId);
        grade.setCourseCode(AcademicCalculator.normalizeCourseCode(request.courseCode()));
        grade.setCourseName(request.courseName().trim());
        String semester = request.semester() == null ? null : request.semester().trim();
        if (semester == null || !semester.matches("\\d{4}-\\d{4}-[12]")) {
            throw new BusinessException("学期格式应为2025-2026-1或2025-2026-2");
        }
        String[] parts = semester.split("-");
        try {
            if (Integer.parseInt(parts[1]) != Integer.parseInt(parts[0]) + 1) {
                throw new BusinessException("学期后一年应为前一年+1，例如2026-2027-2");
            }
        } catch (NumberFormatException e) {
            throw new BusinessException("学期年份必须为数字");
        }
        grade.setSemester(semester);
        grade.setRequirementId(resolveRequirement(selectedPlan, grade.getCourseCode(), request.requirementId()));
        grade.setCredit(request.credit());
        grade.setScore(request.score());
        grade.setGradePoint(request.gradePoint());
        grade.setPassed(request.passed());
        grade.setIncludedInGpa(request.includedInGpa() == null || request.includedInGpa());
        grade.setConfirmed(request.confirmed() == null || request.confirmed());
        grade.setSourceAttachmentId(request.sourceAttachmentId());
        grade.setUpdatedAt(LocalDateTime.now());
    }

    private Long resolveRequirement(CurriculumPlan plan, String courseCode, Long requestedRequirementId) {
        if (plan == null) {
            if (requestedRequirementId != null) throw new BusinessException("请先选择培养方案，再设置课程类别");
            return null;
        }
        if (courseCode != null) {
            CurriculumCourse match = courses.selectOne(Wrappers.<CurriculumCourse>lambdaQuery()
                    .eq(CurriculumCourse::getPlanId, plan.getId())
                    .eq(CurriculumCourse::getCourseCode, courseCode).last("LIMIT 1"));
            if (match != null) return match.getRequirementId();
        }
        if (requestedRequirementId == null) return null;
        CurriculumRequirement requirement = requirements.selectById(requestedRequirementId);
        if (requirement == null || !plan.getId().equals(requirement.getPlanId())) {
            throw new BusinessException("课程类别不属于当前培养方案");
        }
        return requirement.getId();
    }

    private void remapClassifications(Long userId, Long planId) {
        List<GradeRecord> records = userGrades(userId);
        if (records.isEmpty()) return;
        List<CurriculumRequirement> planRequirements = requirements(planId);
        Map<Long, CurriculumRequirement> requirementsById = planRequirements.stream()
                .collect(Collectors.toMap(CurriculumRequirement::getId, Function.identity()));
        Map<String, CurriculumRequirement> requirementsByCategory = planRequirements.stream()
                .collect(Collectors.toMap(CurriculumRequirement::getCategoryCode, Function.identity()));
        Map<String, CurriculumCourse> limitedByCode = limitedCourses(planId).stream()
                .filter(course -> AcademicCalculator.normalizeCourseCode(course.getCourseCode()) != null)
                .collect(Collectors.toMap(course -> AcademicCalculator.normalizeCourseCode(course.getCourseCode()),
                        Function.identity(), (left, right) -> left));

        Set<Long> oldRequirementIds = records.stream().map(GradeRecord::getRequirementId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CurriculumRequirement> oldRequirements = oldRequirementIds.isEmpty() ? Map.of()
                : requirements.selectBatchIds(oldRequirementIds).stream()
                        .collect(Collectors.toMap(CurriculumRequirement::getId, Function.identity()));

        for (GradeRecord grade : records) {
            CurriculumRequirement next = null;
            String code = AcademicCalculator.normalizeCourseCode(grade.getCourseCode());
            CurriculumCourse limited = code == null ? null : limitedByCode.get(code);
            if (limited != null) {
                next = requirementsById.get(limited.getRequirementId());
            } else if (grade.getRequirementId() != null) {
                CurriculumRequirement old = oldRequirements.get(grade.getRequirementId());
                if (old != null) next = requirementsByCategory.get(old.getCategoryCode());
            }
            Long nextId = next == null ? null : next.getId();
            if (!Objects.equals(nextId, grade.getRequirementId())) {
                grade.setRequirementId(nextId);
                grade.setUpdatedAt(LocalDateTime.now());
                grades.updateById(grade);
            }
        }
    }

    private PlanDetailView selectedDetail(Long userId) {
        CurriculumPlan plan = selectedPlan(userId);
        return plan == null ? null : detail(plan);
    }

    private CurriculumPlan selectedPlan(Long userId) {
        UserCurriculumPlan selection = selections.selectById(userId);
        if (selection == null) return null;
        CurriculumPlan plan = plans.selectById(selection.getPlanId());
        return plan != null && Boolean.TRUE.equals(plan.getConfirmed()) ? plan : null;
    }

    private PlanDetailView detail(CurriculumPlan plan) {
        return new PlanDetailView(plan, requirements(plan.getId()), limitedCourses(plan.getId()));
    }

    private List<CurriculumRequirement> requirements(Long planId) {
        return requirements.selectList(Wrappers.<CurriculumRequirement>lambdaQuery()
                .eq(CurriculumRequirement::getPlanId, planId).orderByAsc(CurriculumRequirement::getSortOrder));
    }

    private List<CurriculumCourse> limitedCourses(Long planId) {
        return courses.selectList(Wrappers.<CurriculumCourse>lambdaQuery()
                .eq(CurriculumCourse::getPlanId, planId)
                .orderByAsc(CurriculumCourse::getGroupName)
                .orderByAsc(CurriculumCourse::getSemester)
                .orderByAsc(CurriculumCourse::getCourseCode));
    }

    private CurriculumPlan requireConfirmedPlan(Long id) {
        CurriculumPlan plan = plans.selectById(id);
        if (plan == null || !Boolean.TRUE.equals(plan.getConfirmed())) {
            throw new BusinessException("培养方案不存在或尚未确认");
        }
        return plan;
    }

    private List<GradeRecord> userGrades(Long userId) {
        return grades.selectList(Wrappers.<GradeRecord>lambdaQuery()
                .eq(GradeRecord::getUserId, userId)
                .orderByDesc(GradeRecord::getSemester)
                .orderByDesc(GradeRecord::getUpdatedAt)
                .orderByDesc(GradeRecord::getId));
    }

    private GradeRecord requireOwnedGrade(Long id) {
        GradeRecord grade = grades.selectById(id);
        if (grade == null || !UserContext.requireUserId().equals(grade.getUserId())) {
            throw new BusinessException("成绩记录不存在或无权访问");
        }
        return grade;
    }
}
