package cn.edu.sdu.assistant.assessment;

import cn.edu.sdu.assistant.assessment.dto.AssessmentAuditView;
import cn.edu.sdu.assistant.assessment.dto.AssessmentReviewRequest;
import cn.edu.sdu.assistant.assessment.entity.AssessmentRecord;
import cn.edu.sdu.assistant.assessment.mapper.AssessmentRecordMapper;
import cn.edu.sdu.assistant.assessment.service.AssessmentService;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 综测审核链路集成测试：真实读写数据库，测试事务结束后自动回滚。
 * 覆盖：学生提交 → 审核员通过、学生越权审核被拒、退回必须填意见、重复审核被拒。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AssessmentReviewIntegrationTest {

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
    private UserMapper users;

    private Long studentId;
    private Long reviewerId;

    @BeforeEach
    void setUp() {
        studentId = insertUser("STUDENT");
        reviewerId = insertUser("REVIEWER");
        UserContext.set(studentId, "STUDENT");
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 审核员可以通过学生提交的记录() {
        AssessmentRecord record = draftRecord("PHYSICAL", "BASE", "SPORTS_AWARD");
        UserContext.set(studentId, "STUDENT");
        service.submitRecord(record.getId());
        assertEquals("PENDING", records.selectById(record.getId()).getStatus());

        UserContext.set(reviewerId, "REVIEWER");
        AssessmentRecord reviewed = service.reviewRecord(record.getId(),
                new AssessmentReviewRequest("APPROVED", "材料齐全", "学院老师"));

        AssessmentRecord saved = records.selectById(record.getId());
        assertEquals("APPROVED", saved.getStatus());
        assertNotNull(saved.getReviewedAt());
        assertEquals("学院老师", reviewed.getReviewer());
    }

    @Test
    void 学生账号不能执行审核() {
        AssessmentRecord record = draftRecord("PHYSICAL", "BASE", "SPORTS_AWARD");
        service.submitRecord(record.getId());

        UserContext.set(studentId, "STUDENT");
        BusinessException error = assertThrows(BusinessException.class, () ->
                service.reviewRecord(record.getId(), new AssessmentReviewRequest("APPROVED", null, "学生自己")));
        assertTrue(error.getMessage().contains("学院审核账号"));
        assertEquals("PENDING", records.selectById(record.getId()).getStatus());
    }

    @Test
    void 退回时必须填写审核意见() {
        AssessmentRecord record = draftRecord("PHYSICAL", "BASE", "SPORTS_AWARD");
        service.submitRecord(record.getId());

        UserContext.set(reviewerId, "REVIEWER");
        BusinessException error = assertThrows(BusinessException.class, () ->
                service.reviewRecord(record.getId(), new AssessmentReviewRequest("REJECTED", "  ", "学院老师")));
        assertTrue(error.getMessage().contains("审核意见"));
        assertEquals("PENDING", records.selectById(record.getId()).getStatus());
    }

    @Test
    void 已审核的记录不能重复审核() {
        AssessmentRecord record = draftRecord("PHYSICAL", "BASE", "SPORTS_AWARD");
        service.submitRecord(record.getId());

        UserContext.set(reviewerId, "REVIEWER");
        service.reviewRecord(record.getId(), new AssessmentReviewRequest("APPROVED", null, "学院老师"));
        BusinessException error = assertThrows(BusinessException.class, () ->
                service.reviewRecord(record.getId(), new AssessmentReviewRequest("REJECTED", "重复操作", "学院老师")));
        assertTrue(error.getMessage().contains("待审核"));
    }

    /** 学生本人不能修改他人记录：按用户隔离 */
    @Test
    void 学生不能提交他人记录() {
        AssessmentRecord other = draftRecord("PHYSICAL", "BASE", "SPORTS_AWARD");
        Long another = insertUser("STUDENT");
        UserContext.set(another, "STUDENT");
        assertThrows(BusinessException.class, () -> service.submitRecord(other.getId()));
    }

    @Test
    void 提交与审核过程会留下历史记录() {
        AssessmentRecord record = draftRecord("PHYSICAL", "BASE", "SPORTS_AWARD");
        service.submitRecord(record.getId());

        List<AssessmentAuditView> submitted = service.history(record.getId());
        assertEquals(1, submitted.size());
        assertEquals("DRAFT", submitted.getFirst().fromStatus());
        assertEquals("PENDING", submitted.getFirst().toStatus());

        UserContext.set(reviewerId, "REVIEWER");
        service.reviewRecord(record.getId(),
                new AssessmentReviewRequest("APPROVED", "材料齐全", "学院老师"));

        List<AssessmentAuditView> all = service.history(record.getId());
        assertEquals(2, all.size());
        AssessmentAuditView reviewed = all.get(1);
        assertEquals("PENDING", reviewed.fromStatus());
        assertEquals("APPROVED", reviewed.toStatus());
        assertEquals("材料齐全", reviewed.comment());
        assertEquals("集成测试REVIEWER", reviewed.operatorName());
    }

    @Test
    void 学生不能查看他人的审核历史() {
        AssessmentRecord record = draftRecord("PHYSICAL", "BASE", "SPORTS_AWARD");
        service.submitRecord(record.getId());

        Long another = insertUser("STUDENT");
        UserContext.set(another, "STUDENT");
        BusinessException error = assertThrows(BusinessException.class, () -> service.history(record.getId()));
        assertTrue(error.getMessage().contains("无权"));
    }

    private AssessmentRecord draftRecord(String category, String section, String item) {
        AssessmentRecord record = new AssessmentRecord();
        record.setUserId(studentId);
        record.setAcademicYear("2025-2026");
        record.setCategoryCode(category);
        record.setSectionCode(section);
        record.setItemCode(item);
        record.setScore(new BigDecimal("5.00"));
        record.setTeamIndex(1);
        record.setStatus("DRAFT");
        record.setCreatedAt(LocalDateTime.now());
        records.insert(record);
        return record;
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
