package cn.edu.sdu.assistant.assessment.service;

import cn.edu.sdu.assistant.academic.service.AcademicService;
import cn.edu.sdu.assistant.assessment.dto.AssessmentAssignRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentAuditView;
import cn.edu.sdu.assistant.assessment.dto.AssessmentCalculation;
import cn.edu.sdu.assistant.assessment.dto.AssessmentOverview;
import cn.edu.sdu.assistant.assessment.dto.AssessmentProfileRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentRecordRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewPendingItem;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewStats;
import cn.edu.sdu.assistant.assessment.dto.AssessmentRuleView;
import cn.edu.sdu.assistant.assessment.dto.AssessmentTransferRequest;
import cn.edu.sdu.assistant.assessment.dto.CollegePendingStat;
import cn.edu.sdu.assistant.assessment.dto.ReviewerOption;
import cn.edu.sdu.assistant.assessment.entity.AssessmentAssignmentLog;
import cn.edu.sdu.assistant.assessment.entity.AssessmentProfile;
import cn.edu.sdu.assistant.assessment.entity.AssessmentRecord;
import cn.edu.sdu.assistant.assessment.entity.AssessmentRuleSet;
import cn.edu.sdu.assistant.assessment.mapper.AssessmentAssignmentLogMapper;
import cn.edu.sdu.assistant.assessment.mapper.AssessmentProfileMapper;
import cn.edu.sdu.assistant.assessment.mapper.AssessmentRecordMapper;
import cn.edu.sdu.assistant.assessment.mapper.AssessmentRuleSetMapper;
import cn.edu.sdu.assistant.assessment.service.AssessmentRuleCatalog.CategoryRule;
import cn.edu.sdu.assistant.assessment.service.AssessmentRuleCatalog.ItemRule;
import cn.edu.sdu.assistant.assessment.service.AssessmentRuleCatalog.Option;
import cn.edu.sdu.assistant.assessment.service.AssessmentRuleCatalog.SectionRule;
import cn.edu.sdu.assistant.college.dto.ReviewScopeView;
import cn.edu.sdu.assistant.college.entity.College;
import cn.edu.sdu.assistant.college.service.CollegeService;
import cn.edu.sdu.assistant.common.audit.entity.AuditRecord;
import cn.edu.sdu.assistant.common.audit.mapper.AuditRecordMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.file.entity.FileAttachment;
import cn.edu.sdu.assistant.file.mapper.FileAttachmentMapper;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AssessmentService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    /** 允许本人修改/提交的状态；PENDING 与 APPROVED 需先由学院退回 */
    private static final Set<String> EDITABLE_STATUSES = Set.of("DRAFT", "CONFIRMED", "REJECTED");
    private static final DateTimeFormatter EXPORT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AssessmentRuleSetMapper ruleSets;
    private final AssessmentProfileMapper profiles;
    private final AssessmentRecordMapper records;
    private final AuditRecordMapper audits;
    private final AssessmentAssignmentLogMapper assignmentLogs;
    private final AcademicService academicService;
    private final FileAttachmentMapper attachments;
    private final UserMapper users;
    private final CollegeService collegeService;

    public AssessmentRuleView rules(String academicYear) {
        String year = normalizeYear(academicYear);
        AssessmentRuleSet set = ruleSet(year);
        AssessmentRuleView.MoralRule moral = new AssessmentRuleView.MoralRule(
                new BigDecimal("70"), new BigDecimal("70"), new BigDecimal("10"), new BigDecimal("20"),
                "德育=记实70分-扣分+同学互评（≤10）+教师评议（≤20）；≥90优秀、≥80良好、≥60合格、<60不合格。");
        AssessmentRuleView.ComprehensiveRule comprehensive = new AssessmentRuleView.ComprehensiveRule(
                new BigDecimal("0.9"), new BigDecimal("0.1"),
                "综合评价成绩=学业水平（学分加权平均分）×90%+素质能力×10%；素质能力=身心15+文艺15+劳动25+创新45。");
        return new AssessmentRuleView(
                year,
                set.getAcademicYear(),
                set.getRuleVersion(),
                set.getSourceDocument(),
                Boolean.TRUE.equals(set.getConfirmed()),
                set.getNote(),
                AssessmentRuleCatalog.categories(),
                moral,
                comprehensive);
    }

    public AssessmentOverview overview(String academicYear) {
        Long userId = UserContext.requireUserId();
        String year = normalizeYear(academicYear);
        AssessmentProfile profile = profile(userId, year);
        List<AssessmentRecord> userRecords = userRecords(userId, year);
        BigDecimal academicScore = academicService.overview().weightedScore();
        AssessmentCalculation calculation = AssessmentCalculator.calculate(userRecords, profile, academicScore);
        String note = academicScore == null
                ? "学业成绩尚未录入，综合评价总分待学业中心有已确认成绩后生成；素养分可先行记录。"
                : "学业分取自学业中心的学分加权平均分；若学校公布换算口径，以学校口径为准。";
        return new AssessmentOverview(year, rules(year), profile, academicScore, calculation, userRecords, note);
    }

    public AssessmentProfile profile(String academicYear) {
        return profile(UserContext.requireUserId(), normalizeYear(academicYear));
    }

    @Transactional
    public AssessmentProfile saveProfile(AssessmentProfileRequest request) {
        Long userId = UserContext.requireUserId();
        String year = normalizeYear(request.academicYear());
        AssessmentProfile profile = profiles.selectOne(Wrappers.<AssessmentProfile>lambdaQuery()
                .eq(AssessmentProfile::getUserId, userId)
                .eq(AssessmentProfile::getAcademicYear, year)
                .last("LIMIT 1"));
        if (profile == null) {
            profile = new AssessmentProfile();
            profile.setUserId(userId);
            profile.setAcademicYear(year);
        }
        profile.setPhysicalTestPassed(Boolean.TRUE.equals(request.physicalTestPassed()));
        profile.setMoralDeduction(nz(request.moralDeduction()));
        profile.setMoralPeerReview(nz(request.moralPeerReview()));
        profile.setMoralTeacherReview(nz(request.moralTeacherReview()));
        profile.setUpdatedAt(LocalDateTime.now());
        if (profile.getId() == null) profiles.insert(profile);
        else profiles.updateById(profile);
        return profile;
    }

    public List<AssessmentRecord> records(String academicYear) {
        return userRecords(UserContext.requireUserId(), normalizeYear(academicYear));
    }

    @Transactional
    public AssessmentRecord createRecord(AssessmentRecordRequest request) {
        AssessmentRecord record = new AssessmentRecord();
        record.setUserId(UserContext.requireUserId());
        record.setCreatedAt(LocalDateTime.now());
        apply(record, request);
        records.insert(record);
        return record;
    }

    @Transactional
    public AssessmentRecord updateRecord(Long id, AssessmentRecordRequest request) {
        AssessmentRecord record = requireOwned(id);
        if (!editable(record)) {
            throw new BusinessException("该记录已提交或已通过审核，需学院退回后才能修改");
        }
        apply(record, request);
        records.updateById(record);
        return record;
    }

    @Transactional
    public void deleteRecord(Long id) {
        AssessmentRecord record = requireOwned(id);
        if (!editable(record)) {
            throw new BusinessException("该记录已提交或已通过审核，不能删除");
        }
        records.deleteById(record.getId());
    }

    /** 单条提交学院审核 */
    @Transactional
    public AssessmentRecord submitRecord(Long id) {
        AssessmentRecord record = requireOwned(id);
        if (!editable(record)) throw new BusinessException("该记录已在审核流程中，无需重复提交");
        String before = normalizeStatus(record.getStatus());
        markSubmitted(record);
        persistSubmitted(record);
        audit(record, before, "PENDING", null);
        return record;
    }

    /** 批量提交当前学年所有可提交记录 */
    @Transactional
    public Map<String, Object> submitAll(String academicYear) {
        Long userId = UserContext.requireUserId();
        String year = normalizeYear(academicYear);
        List<AssessmentRecord> pending = records.selectList(Wrappers.<AssessmentRecord>lambdaQuery()
                .eq(AssessmentRecord::getUserId, userId)
                .eq(AssessmentRecord::getAcademicYear, year)
                .in(AssessmentRecord::getStatus, EDITABLE_STATUSES));
        for (AssessmentRecord record : pending) {
            String before = normalizeStatus(record.getStatus());
            markSubmitted(record);
            persistSubmitted(record);
            audit(record, before, "PENDING", null);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("academicYear", year);
        out.put("submitted", pending.size());
        return out;
    }

    /** 审核节点：学院审核按负责学院，管理员可审核全校 */
    @Transactional
    public AssessmentRecord reviewRecord(Long id, AssessmentReviewRequest request) {
        UserContext.requireReviewerOrAdmin();
        AssessmentRecord record = records.selectById(id);
        if (record == null) {
            throw new BusinessException("综测记录不存在");
        }
        requireStudentInScope(record.getUserId(), "审核");
        if (!"PENDING".equals(record.getStatus())) {
            throw new BusinessException("只有待审核的记录才能审核");
        }
        String decision = request.decision() == null ? "" : request.decision().trim().toUpperCase();
        if (!"APPROVED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new BusinessException("审核结果仅支持通过或退回");
        }
        String comment = trim(request.comment());
        if ("REJECTED".equals(decision) && comment == null) {
            throw new BusinessException("退回时请填写审核意见");
        }
        String before = normalizeStatus(record.getStatus());
        record.setStatus(decision);
        record.setReviewer(trim(request.reviewer()) == null ? reviewerDisplayName() : trim(request.reviewer()));
        record.setReviewComment(comment);
        record.setReviewedAt(LocalDateTime.now());
        record.setUpdatedAt(LocalDateTime.now());
        records.updateById(record);
        audit(record, before, decision, comment);
        return record;
    }

    /** 查看某条综测记录的提交/审核历史：本人、学院审核或管理员可看 */
    public List<AssessmentAuditView> history(Long recordId) {
        AssessmentRecord record = records.selectById(recordId);
        if (record == null) throw new BusinessException("综测记录不存在");
        Long userId = UserContext.requireUserId();
        if (!userId.equals(record.getUserId())) {
            UserContext.requireReviewerOrAdmin();
            requireStudentInScope(record.getUserId(), "查看该学生的审核历史");
        }
        List<AuditRecord> logs = audits.selectList(Wrappers.<AuditRecord>lambdaQuery()
                .eq(AuditRecord::getBusinessType, "ASSESSMENT_RECORD")
                .eq(AuditRecord::getBusinessId, recordId)
                .orderByAsc(AuditRecord::getCreatedAt)
                .orderByAsc(AuditRecord::getId));
        List<Long> operatorIds = logs.stream().map(AuditRecord::getOperatorId).distinct().toList();
        Map<Long, String> names = operatorIds.isEmpty() ? Map.of()
                : users.selectBatchIds(operatorIds).stream()
                        .collect(Collectors.toMap(User::getId,
                                user -> user.getDisplayName() == null ? "未知用户" : user.getDisplayName(),
                                (first, second) -> first));
        return logs.stream().map(log -> new AssessmentAuditView(log.getId(), log.getFromStatus(),
                log.getToStatus(), log.getComment(), names.get(log.getOperatorId()), log.getCreatedAt())).toList();
    }

    private void audit(AssessmentRecord record, String fromStatus, String toStatus, String comment) {
        AuditRecord log = new AuditRecord();
        log.setBusinessType("ASSESSMENT_RECORD");
        log.setBusinessId(record.getId());
        log.setOperatorId(UserContext.requireUserId());
        log.setFromStatus(fromStatus);
        log.setToStatus(toStatus);
        log.setComment(comment);
        audits.insert(log);
    }

    private String normalizeStatus(String status) {
        return status == null || status.isBlank() ? "DRAFT" : status;
    }

    /** 综测审核台：学院审核按负责学院返回，管理员返回全校待审记录 */
    public List<AssessmentReviewPendingItem> reviewPendingRecords(String academicYear) {
        UserContext.requireReviewerOrAdmin();
        String year = normalizeYear(academicYear);
        boolean admin = "ADMIN".equals(UserContext.requireRole());
        List<Long> studentIds;
        Map<Long, String> collegeNames;
        if (admin) {
            studentIds = users.selectList(Wrappers.<User>lambdaQuery()
                            .eq(User::getRole, "STUDENT"))
                    .stream().map(User::getId).toList();
            collegeNames = collegeService.list(true).stream()
                    .collect(Collectors.toMap(College::getId, College::getCollegeName));
        } else {
            List<College> scopeColleges = collegeService.collegesOfReviewer(UserContext.requireUserId());
            if (scopeColleges.isEmpty()) return List.of();
            List<Long> collegeIds = scopeColleges.stream().map(College::getId).toList();
            studentIds = users.selectList(Wrappers.<User>lambdaQuery()
                            .eq(User::getRole, "STUDENT")
                            .in(User::getCollegeId, collegeIds))
                    .stream().map(User::getId).toList();
            collegeNames = scopeColleges.stream()
                    .collect(Collectors.toMap(College::getId, College::getCollegeName));
        }
        if (studentIds.isEmpty()) return List.of();
        List<AssessmentRecord> pending = records.selectList(Wrappers.<AssessmentRecord>lambdaQuery()
                .eq(AssessmentRecord::getAcademicYear, year)
                .eq(AssessmentRecord::getStatus, "PENDING")
                .in(AssessmentRecord::getUserId, studentIds)
                .orderByAsc(AssessmentRecord::getSubmittedAt)
                .orderByAsc(AssessmentRecord::getId));
        Map<Long, User> userMap = studentMap(pending);
        Map<Long, String> evidenceNames = evidenceNames(pending);
        List<Long> assigneeIds = pending.stream().map(AssessmentRecord::getAssigneeId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, String> assigneeNames = assigneeIds.isEmpty() ? Map.of()
                : users.selectBatchIds(assigneeIds).stream().collect(Collectors.toMap(User::getId,
                        user -> user.getDisplayName() == null ? "未知用户" : user.getDisplayName(), (a, b) -> a));
        return pending.stream().map(record -> {
            User student = userMap.get(record.getUserId());
            Long collegeId = student == null ? null : student.getCollegeId();
            return new AssessmentReviewPendingItem(record, record.getUserId(),
                    student == null ? null : student.getStudentNo(),
                    student == null ? null : student.getDisplayName(),
                    collegeId, collegeId == null ? null : collegeNames.get(collegeId),
                    record.getAssigneeId(),
                    record.getAssigneeId() == null ? null : assigneeNames.get(record.getAssigneeId()),
                    record.getEvidenceAttachmentId() == null ? null
                            : evidenceNames.get(record.getEvidenceAttachmentId()));
        }).toList();
    }

    /** 转交一条待审记录：目标审核员必须负责该学生所在学院 */
    @Transactional
    public AssessmentRecord transfer(Long id, AssessmentTransferRequest request) {
        UserContext.requireReviewer();
        if (request.toUserId() == null) throw new BusinessException("请选择接收审核员");
        AssessmentRecord record = records.selectById(id);
        if (record == null) throw new BusinessException("综测记录不存在");
        requireStudentInScope(record.getUserId(), "转交");
        requirePending(record);
        Long currentUserId = UserContext.requireUserId();
        if (currentUserId.equals(request.toUserId())) throw new BusinessException("不能转交给自己");
        User target = requireReviewerCovering(request.toUserId(), record.getUserId());
        if (request.toUserId().equals(record.getAssigneeId())) {
            throw new BusinessException("该记录已由" + target.getDisplayName() + "处理，无需重复转交");
        }
        Long previous = record.getAssigneeId();
        saveAssignee(record, request.toUserId());
        assignmentLog(record.getId(), "TRANSFER", previous, request.toUserId(),
                currentUserId, trim(request.remark()));
        return record;
    }

    /** 批量分配待审记录：所有记录都必须在当前审核范围内，且处理人负责对应学院 */
    @Transactional
    public Map<String, Object> assign(AssessmentAssignRequest request) {
        UserContext.requireReviewer();
        Long operatorId = UserContext.requireUserId();
        List<Long> ids = request.recordIds().stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) throw new BusinessException("请选择要分配的待审记录");
        List<AssessmentRecord> found = records.selectBatchIds(ids);
        if (found.size() != ids.size()) throw new BusinessException("部分记录不存在");
        for (AssessmentRecord record : found) {
            requireStudentInScope(record.getUserId(), "分配");
            requirePending(record);
        }
        User target = requireReviewerCovering(request.assigneeId(), null);
        List<Long> targetColleges = collegeService.collegeIdsOfUser(target.getId());
        for (AssessmentRecord record : found) {
            College college = collegeService.collegeOfStudent(record.getUserId());
            if (college == null || !targetColleges.contains(college.getId())) {
                throw new BusinessException("处理人未负责学生所在学院，无法分配");
            }
        }
        for (AssessmentRecord record : found) {
            Long previous = record.getAssigneeId();
            saveAssignee(record, target.getId());
            assignmentLog(record.getId(), "ASSIGN", previous, target.getId(), operatorId, trim(request.remark()));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("assigned", found.size());
        out.put("assigneeId", target.getId());
        out.put("assigneeName", target.getDisplayName());
        return out;
    }

    /** 审核台统计：按负责学院统计待审、已分配与未分配数量 */
    public AssessmentReviewStats reviewStats() {
        UserContext.requireReviewer();
        List<College> scopeColleges = collegeService.collegesOfReviewer(UserContext.requireUserId());
        if (scopeColleges.isEmpty()) {
            return new AssessmentReviewStats(0, 0, 0, 0, List.of());
        }
        List<Long> collegeIds = scopeColleges.stream().map(College::getId).toList();
        Map<Long, Long> studentCollege = users.selectList(Wrappers.<User>lambdaQuery()
                        .eq(User::getRole, "STUDENT")
                        .in(User::getCollegeId, collegeIds))
                .stream().collect(Collectors.toMap(User::getId, User::getCollegeId, (a, b) -> a));
        if (studentCollege.isEmpty()) {
            return new AssessmentReviewStats(0, 0, 0, reviewersInScope().size(),
                    scopeColleges.stream().map(college -> new CollegePendingStat(college.getId(),
                            college.getCollegeName(), 0, 0, 0)).toList());
        }
        List<AssessmentRecord> pending = records.selectList(Wrappers.<AssessmentRecord>lambdaQuery()
                .eq(AssessmentRecord::getStatus, "PENDING")
                .in(AssessmentRecord::getUserId, studentCollege.keySet()));
        Map<Long, int[]> byCollege = new LinkedHashMap<>();
        scopeColleges.forEach(college -> byCollege.put(college.getId(), new int[3]));
        for (AssessmentRecord record : pending) {
            Long collegeId = studentCollege.get(record.getUserId());
            int[] counters = byCollege.get(collegeId);
            if (counters == null) continue;
            counters[0]++;
            if (record.getAssigneeId() == null) counters[2]++;
            else counters[1]++;
        }
        List<CollegePendingStat> stats = scopeColleges.stream()
                .map(college -> {
                    int[] counters = byCollege.get(college.getId());
                    return new CollegePendingStat(college.getId(), college.getCollegeName(),
                            counters[0], counters[1], counters[2]);
                }).toList();
        int assigned = pending.stream().filter(record -> record.getAssigneeId() != null).toList().size();
        return new AssessmentReviewStats(pending.size(), assigned, pending.size() - assigned,
                reviewersInScope().size(), stats);
    }

    /** 可转交/分配的审核员：与当前账号至少共同负责一个学院 */
    public List<ReviewerOption> reviewReviewers() {
        UserContext.requireReviewer();
        List<Long> scope = collegeService.collegeIdsOfUser(UserContext.requireUserId());
        if (scope.isEmpty()) return List.of();
        List<User> reviewers = users.selectList(Wrappers.<User>lambdaQuery()
                .eq(User::getRole, "REVIEWER")
                .orderByAsc(User::getStudentNo));
        List<ReviewerOption> options = new ArrayList<>();
        for (User reviewer : reviewers) {
            List<Long> colleges = collegeService.collegeIdsOfUser(reviewer.getId());
            if (colleges.stream().noneMatch(scope::contains)) continue;
            options.add(new ReviewerOption(reviewer.getId(), reviewer.getStudentNo(),
                    reviewer.getDisplayName(), colleges));
        }
        return options;
    }

    /** 当前范围内共同负责的审核员数量 */
    private List<User> reviewersInScope() {
        List<Long> scope = collegeService.collegeIdsOfUser(UserContext.requireUserId());
        if (scope.isEmpty()) return List.of();
        return users.selectList(Wrappers.<User>lambdaQuery().eq(User::getRole, "REVIEWER"))
                .stream().filter(user -> collegeService.collegeIdsOfUser(user.getId()).stream()
                        .anyMatch(scope::contains)).toList();
    }

    private void requirePending(AssessmentRecord record) {
        if (!"PENDING".equals(record.getStatus())) {
            throw new BusinessException("只有待审核的记录才能分配或转交");
        }
    }

    private User requireReviewerCovering(Long userId, Long studentUserId) {
        User reviewer = users.selectById(userId);
        if (reviewer == null || !"REVIEWER".equals(reviewer.getRole())) {
            throw new BusinessException("处理人必须是学院审核账号");
        }
        if (studentUserId != null) {
            College college = collegeService.collegeOfStudent(studentUserId);
            if (college == null || !collegeService.collegeIdsOfUser(userId).contains(college.getId())) {
                throw new BusinessException("目标审核员未负责该学生所在学院");
            }
        }
        return reviewer;
    }

    private void saveAssignee(AssessmentRecord record, Long assigneeId) {
        LocalDateTime now = LocalDateTime.now();
        record.setAssigneeId(assigneeId);
        record.setAssignedAt(assigneeId == null ? null : now);
        record.setUpdatedAt(now);
        records.updateById(record);
    }

    private void assignmentLog(Long recordId, String action, Long fromUserId, Long toUserId,
                               Long operatorId, String remark) {
        AssessmentAssignmentLog log = new AssessmentAssignmentLog();
        log.setRecordId(recordId);
        log.setAction(action);
        log.setFromUserId(fromUserId);
        log.setToUserId(toUserId);
        log.setOperatorId(operatorId);
        log.setRemark(remark);
        log.setCreatedAt(LocalDateTime.now());
        assignmentLogs.insert(log);
    }

    /** 当前审核账号的学院范围：未分配学院时前端展示提示 */
    public ReviewScopeView reviewScope() {
        return collegeService.scope();
    }

    /** 校验待审学生是否属于当前审核账号负责的学院，越权与无学院均拒绝；管理员不限学院 */
    private void requireStudentInScope(Long studentUserId, String action) {
        if ("ADMIN".equals(UserContext.requireRole())) return;
        List<Long> scope = collegeService.collegeIdsOfUser(UserContext.requireUserId());
        if (scope.isEmpty()) {
            throw new BusinessException("当前审核账号尚未分配负责学院，无法" + action + "，请联系管理员");
        }
        College college = collegeService.collegeOfStudent(studentUserId);
        if (college == null) {
            throw new BusinessException("该学生尚未归属学院，暂无法" + action);
        }
        if (!scope.contains(college.getId())) {
            throw new BusinessException("该学生不属于你负责的学院，无法" + action);
        }
    }

    /** 导出当前学年的综测汇总与明细（xlsx，两个工作表） */
    public byte[] exportExcel(String academicYear) {
        Long userId = UserContext.requireUserId();
        String year = normalizeYear(academicYear);
        AssessmentProfile profile = profile(userId, year);
        List<AssessmentRecord> userRecords = userRecords(userId, year);
        BigDecimal academicScore = academicService.overview().weightedScore();
        AssessmentCalculation calculation = AssessmentCalculator.calculate(userRecords, profile, academicScore);
        AssessmentRuleView ruleView = rules(year);

        Map<String, String> categoryNames = new LinkedHashMap<>();
        Map<String, String> sectionNames = new LinkedHashMap<>();
        for (CategoryRule category : ruleView.categories()) {
            categoryNames.put(category.code(), category.name());
            for (SectionRule section : category.sections()) sectionNames.put(section.code(), section.name());
        }
        Map<Long, String> evidenceNames = evidenceNames(userRecords);

        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle headerStyle = headerStyle(workbook);
            CellStyle bodyStyle = bodyStyle(workbook);
            CellStyle wrapStyle = wrapStyle(workbook);

            // 工作表 1：汇总
            Sheet summary = workbook.createSheet("综测汇总");
            String[][] summaryRows = {
                    {"学年", year},
                    {"规则版本", ruleView.ruleVersion()},
                    {"规则来源", ruleView.sourceDocument()},
                    {"学业水平（学分加权平均分）", plain(academicScore)},
                    {"素质能力", plain(calculation.abilityScore())},
                    {"综合评价", plain(calculation.comprehensiveScore())},
                    {"德育", plain(calculation.moral().score()) + "（" + calculation.moral().grade() + "）"},
                    {"德育扣分", plain(profile.getMoralDeduction())},
                    {"同学互评", plain(profile.getMoralPeerReview())},
                    {"教师评议", plain(profile.getMoralTeacherReview())},
                    {"体测达标", Boolean.TRUE.equals(profile.getPhysicalTestPassed()) ? "是" : "否"},
                    {"身心素养", plain(calculation.physicalScore()) + " / 15"},
                    {"文艺素养", plain(calculation.artScore()) + " / 15"},
                    {"劳动素养", plain(calculation.laborScore()) + " / 25"},
                    {"创新素养", plain(calculation.innovationScore()) + " / 45"},
                    {"说明", ruleView.comprehensive().note()}
            };
            for (int i = 0; i < summaryRows.length; i++) {
                Row row = summary.createRow(i);
                setCell(row, 0, summaryRows[i][0], headerStyle);
                setCell(row, 1, summaryRows[i][1], wrapStyle);
                summary.setColumnWidth(0, 30 * 256);
                summary.setColumnWidth(1, 70 * 256);
            }

            // 工作表 2：明细
            Sheet detail = workbook.createSheet("综测明细");
            String[] headers = {"序号", "类别", "基础/成果", "计分项目", "级别", "身份/位次", "奖项/结果",
                    "团队序号", "数量", "项目名称", "认定分", "系统分", "状态", "审核人", "审核意见",
                    "备注", "证明材料", "提交时间", "审核时间"};
            int[] widths = {8, 12, 12, 28, 12, 14, 16, 10, 10, 26, 10, 10, 12, 14, 30, 30, 26, 18, 18};
            Row headerRow = detail.createRow(0);
            headerRow.setHeightInPoints(22);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
                detail.setColumnWidth(i, widths[i] * 256);
            }
            int index = 1;
            for (AssessmentRecord record : userRecords) {
                ItemRule item = AssessmentRuleCatalog.item(record.getItemCode());
                Row row = detail.createRow(index);
                row.setHeightInPoints(20);
                setCell(row, 0, String.valueOf(index), bodyStyle);
                setCell(row, 1, categoryNames.getOrDefault(record.getCategoryCode(), record.getCategoryCode()), bodyStyle);
                setCell(row, 2, sectionNames.getOrDefault(record.getSectionCode(), record.getSectionCode()), bodyStyle);
                setCell(row, 3, item == null ? record.getItemCode() : item.getName(), bodyStyle);
                setCell(row, 4, optionName(item == null ? null : item.getLevels(), record.getLevelCode()), bodyStyle);
                setCell(row, 5, optionName(item == null ? null : item.getRoles(), record.getRoleCode()), bodyStyle);
                setCell(row, 6, optionName(item == null ? null : item.getAwards(), record.getAwardCode()), bodyStyle);
                setCell(row, 7, Boolean.TRUE.equals(item != null && item.isTeamIndex()) ? String.valueOf(record.getTeamIndex()) : "", bodyStyle);
                setCell(row, 8, record.getQuantity() == null ? "" : plain(record.getQuantity()), bodyStyle);
                setCell(row, 9, record.getGroupKey(), wrapStyle);
                setCell(row, 10, record.getReviewScore() == null ? "" : plain(record.getReviewScore()), bodyStyle);
                setCell(row, 11, plain(record.getScore()), bodyStyle);
                setCell(row, 12, statusLabel(record.getStatus()), bodyStyle);
                setCell(row, 13, record.getReviewer(), bodyStyle);
                setCell(row, 14, record.getReviewComment(), wrapStyle);
                setCell(row, 15, record.getNote(), wrapStyle);
                setCell(row, 16, record.getEvidenceAttachmentId() == null ? ""
                        : evidenceNames.getOrDefault(record.getEvidenceAttachmentId(), "附件#" + record.getEvidenceAttachmentId()), bodyStyle);
                setCell(row, 17, record.getSubmittedAt() == null ? "" : record.getSubmittedAt().format(EXPORT_TIME), bodyStyle);
                setCell(row, 18, record.getReviewedAt() == null ? "" : record.getReviewedAt().format(EXPORT_TIME), bodyStyle);
                index++;
            }
            if (!userRecords.isEmpty()) {
                detail.setAutoFilter(new CellRangeAddress(0, index - 1, 0, headers.length - 1));
            }
            detail.createFreezePane(0, 1);

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException("导出综测 Excel 失败：" + e.getMessage());
        }
    }

    private void markSubmitted(AssessmentRecord record) {
        LocalDateTime now = LocalDateTime.now();
        record.setStatus("PENDING");
        record.setSubmittedAt(now);
        record.setReviewer(null);
        record.setReviewComment(null);
        record.setReviewedAt(null);
        record.setAssigneeId(null);
        record.setAssignedAt(null);
        record.setUpdatedAt(now);
    }

    /** 提交时需显式清空审核人与处理人：updateById 默认忽略 null 字段 */
    private void persistSubmitted(AssessmentRecord record) {
        records.update(null, Wrappers.<AssessmentRecord>lambdaUpdate()
                .eq(AssessmentRecord::getId, record.getId())
                .set(AssessmentRecord::getStatus, record.getStatus())
                .set(AssessmentRecord::getSubmittedAt, record.getSubmittedAt())
                .set(AssessmentRecord::getReviewer, null)
                .set(AssessmentRecord::getReviewComment, null)
                .set(AssessmentRecord::getReviewedAt, null)
                .set(AssessmentRecord::getAssigneeId, null)
                .set(AssessmentRecord::getAssignedAt, null)
                .set(AssessmentRecord::getUpdatedAt, record.getUpdatedAt()));
    }

    private boolean editable(AssessmentRecord record) {
        return record.getStatus() == null || EDITABLE_STATUSES.contains(record.getStatus());
    }

    private String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待学院审核";
            case "APPROVED" -> "学院通过";
            case "REJECTED" -> "学院退回";
            default -> "已确认";
        };
    }

    private String optionName(List<Option> options, String code) {
        if (options == null || code == null) return "";
        return options.stream().filter(option -> option.code().equals(code))
                .map(Option::name).findFirst().orElse(code);
    }

    private Map<Long, String> evidenceNames(List<AssessmentRecord> userRecords) {
        List<Long> ids = userRecords.stream().map(AssessmentRecord::getEvidenceAttachmentId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        return attachments.selectBatchIds(ids).stream().collect(Collectors.toMap(
                FileAttachment::getId,
                attachment -> attachment.getOriginalName() == null ? "" : attachment.getOriginalName(),
                (a, b) -> a));
    }

    /** 当前学院审核账号的显示名，作为默认审核人 */
    private String reviewerDisplayName() {
        User reviewer = users.selectById(UserContext.requireUserId());
        return reviewer == null || reviewer.getDisplayName() == null ? "学院审核" : reviewer.getDisplayName();
    }

    /** 批量取记录涉及的学生账号信息 */
    private Map<Long, User> studentMap(List<AssessmentRecord> recordList) {
        List<Long> userIds = recordList.stream().map(AssessmentRecord::getUserId).distinct().toList();
        if (userIds.isEmpty()) return Map.of();
        return users.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
    }

    private CellStyle headerStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    private CellStyle bodyStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        return style;
    }

    private CellStyle wrapStyle(XSSFWorkbook workbook) {
        CellStyle style = bodyStyle(workbook);
        style.setWrapText(true);
        return style;
    }

    private void setCell(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private void apply(AssessmentRecord record, AssessmentRecordRequest request) {
        String year = normalizeYear(request.academicYear());
        ItemRule item = AssessmentRuleCatalog.item(request.itemCode());
        if (item == null) throw new BusinessException("未知的综测计分项目");
        if (!AssessmentRuleCatalog.categoryOf(item.getCode()).equals(request.categoryCode())) {
            throw new BusinessException("计分项目与素养类别不匹配");
        }
        if (!AssessmentRuleCatalog.sectionOf(item.getCode()).equals(request.sectionCode())) {
            throw new BusinessException("计分项目与基础/成果部分不匹配");
        }
        String status = request.status() == null || request.status().isBlank()
                ? "CONFIRMED" : request.status().trim().toUpperCase();
        if (!"CONFIRMED".equals(status) && !"DRAFT".equals(status)) {
            throw new BusinessException("记录状态仅支持草稿或已确认");
        }
        boolean lecture = Boolean.TRUE.equals(request.lecture());
        if (lecture && !item.isLectureAllowed()) throw new BusinessException("该项目不支持讲座类计分");
        String level = option(item.getLevels(), request.levelCode(), "级别");
        String role = option(item.getRoles(), request.roleCode(), "身份/位次");
        String award = option(item.getAwards(), request.awardCode(), "奖项");
        Integer teamIndex = 1;
        if (item.isTeamIndex()) {
            teamIndex = request.teamIndex();
            if (teamIndex == null || teamIndex < 1 || teamIndex > item.getMaxTeamIndex()) {
                throw new BusinessException("团队序号应在1到" + item.getMaxTeamIndex() + "之间");
            }
        }
        BigDecimal quantity = null;
        if (item.isQuantity()) {
            quantity = request.quantity();
            if (quantity == null || quantity.signum() <= 0) throw new BusinessException("请填写大于0的数量");
        }
        BigDecimal reviewScore = request.reviewScore();
        if (reviewScore != null && !item.isManualScore() && !item.isReviewOverride()) {
            throw new BusinessException("该项目不支持填写学院认定分");
        }
        if (reviewScore != null) {
            if (reviewScore.signum() < 0 || reviewScore.compareTo(item.getCap()) > 0) {
                throw new BusinessException("认定分应在0到" + plain(item.getCap()) + "之间");
            }
            reviewScore = reviewScore.setScale(2, RoundingMode.HALF_UP);
        }
        if (item.isManualScore() && reviewScore == null) {
            throw new BusinessException("该项目需填写学院认定分");
        }
        if (item.isGroupKey() && request.groupKey() != null && request.groupKey().trim().length() > 128) {
            throw new BusinessException("项目名称不能超过128个字符");
        }

        record.setAcademicYear(year);
        record.setCategoryCode(AssessmentRuleCatalog.categoryOf(item.getCode()));
        record.setSectionCode(AssessmentRuleCatalog.sectionOf(item.getCode()));
        record.setItemCode(item.getCode());
        record.setLevelCode(level);
        record.setRoleCode(role);
        record.setAwardCode(award);
        record.setLecture(lecture);
        record.setTeamIndex(teamIndex);
        record.setQuantity(quantity);
        record.setGroupKey(item.isGroupKey() ? trim(request.groupKey()) : null);
        record.setReviewScore(reviewScore);
        record.setStatus(status);
        record.setEvidenceAttachmentId(request.evidenceAttachmentId());
        record.setNote(trim(request.note()));
        record.setUpdatedAt(LocalDateTime.now());

        BigDecimal computed = AssessmentCalculator.score(record);
        record.setScore(reviewScore == null ? computed : reviewScore);
    }

    private AssessmentProfile profile(Long userId, String year) {
        AssessmentProfile profile = profiles.selectOne(Wrappers.<AssessmentProfile>lambdaQuery()
                .eq(AssessmentProfile::getUserId, userId)
                .eq(AssessmentProfile::getAcademicYear, year)
                .last("LIMIT 1"));
        if (profile == null) {
            profile = new AssessmentProfile();
            profile.setUserId(userId);
            profile.setAcademicYear(year);
            profile.setPhysicalTestPassed(false);
            profile.setMoralDeduction(ZERO);
            profile.setMoralPeerReview(ZERO);
            profile.setMoralTeacherReview(ZERO);
        }
        return profile;
    }

    private List<AssessmentRecord> userRecords(Long userId, String year) {
        return records.selectList(Wrappers.<AssessmentRecord>lambdaQuery()
                .eq(AssessmentRecord::getUserId, userId)
                .eq(AssessmentRecord::getAcademicYear, year)
                .orderByDesc(AssessmentRecord::getCreatedAt)
                .orderByDesc(AssessmentRecord::getId));
    }

    private AssessmentRecord requireOwned(Long id) {
        AssessmentRecord record = records.selectById(id);
        if (record == null || !UserContext.requireUserId().equals(record.getUserId())) {
            throw new BusinessException("综测记录不存在");
        }
        return record;
    }

    private AssessmentRuleSet ruleSet(String year) {
        AssessmentRuleSet set = ruleSets.selectOne(Wrappers.<AssessmentRuleSet>lambdaQuery()
                .eq(AssessmentRuleSet::getAcademicYear, year)
                .last("LIMIT 1"));
        if (set == null) {
            List<AssessmentRuleSet> latest = ruleSets.selectList(Wrappers.<AssessmentRuleSet>lambdaQuery()
                    .orderByDesc(AssessmentRuleSet::getAcademicYear)
                    .last("LIMIT 1"));
            set = latest.isEmpty() ? null : latest.getFirst();
        }
        if (set == null) {
            set = new AssessmentRuleSet();
            set.setAcademicYear(AssessmentRuleCatalog.RULE_ACADEMIC_YEAR);
            set.setRuleVersion(AssessmentRuleCatalog.RULE_VERSION);
            set.setSourceDocument(AssessmentRuleCatalog.SOURCE_DOCUMENT);
            set.setConfirmed(true);
            set.setNote(AssessmentRuleCatalog.RULE_NOTE);
        }
        return set;
    }

    private String normalizeYear(String academicYear) {
        String year = academicYear == null || academicYear.isBlank()
                ? AssessmentRuleCatalog.RULE_ACADEMIC_YEAR : academicYear.trim();
        if (!year.matches("^\\d{4}-\\d{4}$")) throw new BusinessException("学年格式应为2026-2027");
        return year;
    }

    private String option(List<Option> options, String value, String label) {
        if (options == null || options.isEmpty()) return null;
        if (value == null || value.isBlank()) throw new BusinessException("请选择" + label);
        boolean matched = options.stream().anyMatch(option -> option.code().equals(value));
        if (!matched) throw new BusinessException("请选择有效的" + label);
        return value;
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    private String plain(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }
}
