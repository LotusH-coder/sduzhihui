package cn.edu.sdu.assistant.assessment;

import cn.edu.sdu.assistant.assessment.dto.AssessmentAssignRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewRequest;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewStats;
import cn.edu.sdu.assistant.assessment.dto.AssessmentTransferRequest;
import cn.edu.sdu.assistant.assessment.entity.AssessmentAssignmentLog;
import cn.edu.sdu.assistant.assessment.entity.AssessmentRecord;
import cn.edu.sdu.assistant.assessment.mapper.AssessmentAssignmentLogMapper;
import cn.edu.sdu.assistant.assessment.mapper.AssessmentRecordMapper;
import cn.edu.sdu.assistant.assessment.service.AssessmentService;
import cn.edu.sdu.assistant.college.entity.College;
import cn.edu.sdu.assistant.college.entity.UserCollege;
import cn.edu.sdu.assistant.college.mapper.CollegeMapper;
import cn.edu.sdu.assistant.college.mapper.UserCollegeMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 综测审核任务分配集成测试：转交、批量分配、统计与重新提交清空处理人。
 * 真实读写数据库，测试事务结束后自动回滚。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AssessmentAssignmentIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> env("TEST_DB_URL",
                "jdbc:mysql://localhost:3306/sdu_assistant?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false"));
        registry.add("spring.datasource.username", () -> env("TEST_DB_USERNAME", "sdu"));
        registry.add("spring.datasource.password", () -> env("TEST_DB_PASSWORD", "sdu_dev_2026"));
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    @Autowired
    private AssessmentService service;
    @Autowired
    private AssessmentRecordMapper records;
    @Autowired
    private AssessmentAssignmentLogMapper assignmentLogs;
    @Autowired
    private UserMapper users;
    @Autowired
    private CollegeMapper colleges;
    @Autowired
    private UserCollegeMapper userColleges;

    private Long studentId;
    private Long reviewerId;
    private Long peerReviewerId;
    private Long otherReviewerId;
    private Long collegeId;

    @BeforeEach
    void setUp() {
        collegeId = insertCollege("测试学院");
        Long otherCollegeId = insertCollege("其他学院");
        studentId = insertUser("STUDENT");
        reviewerId = insertUser("REVIEWER");
        peerReviewerId = insertUser("REVIEWER");
        otherReviewerId = insertUser("REVIEWER");
        assignCollege(studentId, collegeId);
        assignReviewerCollege(reviewerId, collegeId);
        assignReviewerCollege(peerReviewerId, collegeId);
        assignReviewerCollege(otherReviewerId, otherCollegeId);
        UserContext.set(studentId, "STUDENT");
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 转交给同学院审核员会记录处理人与留痕() {
        AssessmentRecord record = submittedRecord(studentId);
        Long previousAssignee = record.getAssigneeId();

        UserContext.set(reviewerId, "REVIEWER");
        service.transfer(record.getId(), new AssessmentTransferRequest(peerReviewerId, "请协助审核"));

        AssessmentRecord saved = records.selectById(record.getId());
        assertEquals(peerReviewerId, saved.getAssigneeId());
        assertNotNull(saved.getAssignedAt());

        List<AssessmentAssignmentLog> logs = assignmentLogs.selectList(
                Wrappers.<AssessmentAssignmentLog>lambdaQuery()
                        .eq(AssessmentAssignmentLog::getRecordId, record.getId()));
        assertEquals(1, logs.size());
        assertEquals("TRANSFER", logs.getFirst().getAction());
        assertNull(previousAssignee);
        assertNull(logs.getFirst().getFromUserId());
        assertEquals(peerReviewerId, logs.getFirst().getToUserId());
        assertEquals(reviewerId, logs.getFirst().getOperatorId());
    }

    @Test
    void 不能转交给其他学院的审核员() {
        AssessmentRecord record = submittedRecord(studentId);
        UserContext.set(reviewerId, "REVIEWER");
        BusinessException error = assertThrows(BusinessException.class, () ->
                service.transfer(record.getId(), new AssessmentTransferRequest(otherReviewerId, null)));
        assertTrue(error.getMessage().contains("未负责该学生所在学院"));
        assertNull(records.selectById(record.getId()).getAssigneeId());
    }

    @Test
    void 不能转交给自己() {
        AssessmentRecord record = submittedRecord(studentId);
        UserContext.set(reviewerId, "REVIEWER");
        BusinessException error = assertThrows(BusinessException.class, () ->
                service.transfer(record.getId(), new AssessmentTransferRequest(reviewerId, null)));
        assertTrue(error.getMessage().contains("自己"));
    }

    @Test
    void 批量分配同学院待审记录() {
        AssessmentRecord first = submittedRecord(studentId);
        AssessmentRecord second = submittedRecord(studentId);

        UserContext.set(reviewerId, "REVIEWER");
        var result = service.assign(new AssessmentAssignRequest(
                List.of(first.getId(), second.getId()), peerReviewerId, "统一分配"));

        assertEquals(2, result.get("assigned"));
        assertEquals(peerReviewerId, records.selectById(first.getId()).getAssigneeId());
        assertEquals(peerReviewerId, records.selectById(second.getId()).getAssigneeId());
        assertEquals(2, assignmentLogs.selectCount(Wrappers.<AssessmentAssignmentLog>lambdaQuery()
                .eq(AssessmentAssignmentLog::getAction, "ASSIGN")));
    }

    @Test
    void 批量分配包含其他学院记录时整体拒绝() {
        AssessmentRecord mine = submittedRecord(studentId);
        Long otherStudent = insertUser("STUDENT");
        assignCollege(otherStudent, insertCollege("第三学院"));
        AssessmentRecord other = submittedRecord(otherStudent);

        UserContext.set(reviewerId, "REVIEWER");
        assertThrows(BusinessException.class, () -> service.assign(new AssessmentAssignRequest(
                List.of(mine.getId(), other.getId()), peerReviewerId, null)));
        assertNull(records.selectById(mine.getId()).getAssigneeId());
        assertNull(records.selectById(other.getId()).getAssigneeId());
    }

    @Test
    void 统计按负责学院汇总待审与分配情况() {
        AssessmentRecord assigned = submittedRecord(studentId);
        submittedRecord(studentId);

        UserContext.set(reviewerId, "REVIEWER");
        service.transfer(assigned.getId(), new AssessmentTransferRequest(peerReviewerId, null));
        AssessmentReviewStats stats = service.reviewStats();

        assertEquals(2, stats.pending());
        assertEquals(1, stats.assigned());
        assertEquals(1, stats.unassigned());
        assertEquals(2, stats.reviewerCount());
        assertEquals(1, stats.colleges().size());
        assertEquals(collegeId, stats.colleges().getFirst().collegeId());
        assertEquals(2, stats.colleges().getFirst().pending());
    }

    @Test
    void 可转交审核员不包含其他学院账号() {
        submittedRecord(studentId);
        UserContext.set(reviewerId, "REVIEWER");
        var options = service.reviewReviewers();
        assertTrue(options.stream().anyMatch(option -> option.id().equals(peerReviewerId)));
        assertTrue(options.stream().noneMatch(option -> option.id().equals(otherReviewerId)));
    }

    @Test
    void 退回后重新提交会清空处理人() {
        AssessmentRecord record = submittedRecord(studentId);
        UserContext.set(reviewerId, "REVIEWER");
        service.transfer(record.getId(), new AssessmentTransferRequest(peerReviewerId, null));
        service.reviewRecord(record.getId(), new AssessmentReviewRequest("REJECTED", "材料不足", null));
        assertNotNull(records.selectById(record.getId()).getAssigneeId());

        UserContext.set(studentId, "STUDENT");
        service.submitRecord(record.getId());
        AssessmentRecord saved = records.selectById(record.getId());
        assertEquals("PENDING", saved.getStatus());
        assertNull(saved.getAssigneeId());
        assertNull(saved.getAssignedAt());
    }

    private AssessmentRecord submittedRecord(Long userId) {
        AssessmentRecord record = new AssessmentRecord();
        record.setUserId(userId);
        record.setAcademicYear("2025-2026");
        record.setCategoryCode("PHYSICAL");
        record.setSectionCode("BASE");
        record.setItemCode("SPORTS_AWARD");
        record.setScore(new BigDecimal("5.00"));
        record.setTeamIndex(1);
        record.setStatus("DRAFT");
        record.setCreatedAt(LocalDateTime.now());
        records.insert(record);
        UserContext.set(userId, "STUDENT");
        service.submitRecord(record.getId());
        return records.selectById(record.getId());
    }

    private Long insertCollege(String name) {
        College college = new College();
        college.setCollegeCode("T" + System.nanoTime() + ThreadLocalRandom.current().nextInt(100, 999));
        college.setCollegeName(name);
        college.setEnabled(true);
        college.setSortOrder(99);
        colleges.insert(college);
        return college.getId();
    }

    private void assignCollege(Long userId, Long targetCollegeId) {
        users.update(null, Wrappers.<User>lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getCollegeId, targetCollegeId));
    }

    private void assignReviewerCollege(Long userId, Long targetCollegeId) {
        UserCollege relation = new UserCollege();
        relation.setUserId(userId);
        relation.setCollegeId(targetCollegeId);
        relation.setCreatedAt(LocalDateTime.now());
        userColleges.insert(relation);
    }

    private Long insertUser(String role) {
        User user = new User();
        user.setStudentNo("T" + System.nanoTime() + ThreadLocalRandom.current().nextInt(100, 999));
        user.setPasswordHash("$2a$10$integrationtestplaceholderhashvaluexxxxxxxxxxxxxxxxxxxxx");
        user.setDisplayName("集成测试" + role);
        user.setRole(role);
        user.setStatus("ACTIVE");
        users.insert(user);
        return user.getId();
    }
}
