package cn.edu.sdu.assistant.assessment;

import cn.edu.sdu.assistant.college.dto.CollegeRequest;
import cn.edu.sdu.assistant.college.dto.CollegeUpdateRequest;
import cn.edu.sdu.assistant.college.dto.CollegeView;
import cn.edu.sdu.assistant.college.dto.ReviewScopeView;
import cn.edu.sdu.assistant.college.dto.StudentCollegeView;
import cn.edu.sdu.assistant.college.service.CollegeService;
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

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学院维度集成测试：学院字典维护、学生学院归属、审核员负责学院与审核范围。
 * 真实读写数据库，测试事务结束后自动回滚。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CollegeAdminIntegrationTest {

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
    private CollegeService service;
    @Autowired
    private UserMapper users;

    private Long adminId;
    private Long studentId;
    private Long reviewerId;

    @BeforeEach
    void setUp() {
        adminId = insertUser("ADMIN");
        studentId = insertUser("STUDENT");
        reviewerId = insertUser("REVIEWER");
        UserContext.set(adminId, "ADMIN");
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 学生不能维护学院字典() {
        UserContext.set(studentId, "STUDENT");
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.create(new CollegeRequest("IS", "信息学院", true, 20)));
        assertTrue(error.getMessage().contains("管理员"));
    }

    @Test
    void 学生不能读取管理端学院列表() {
        UserContext.set(studentId, "STUDENT");
        BusinessException error = assertThrows(BusinessException.class, () -> service.adminViews(true));
        assertTrue(error.getMessage().contains("管理员"));
    }

    @Test
    void 管理员可以新增与修改学院() {
        CollegeView created = service.create(new CollegeRequest("CS", "计算机学院", true, 20));
        assertEquals("CS", created.collegeCode());
        assertTrue(created.enabled());

        CollegeView updated = service.update(created.id(), new CollegeUpdateRequest("计算机科学与技术学院", false, 30));
        assertEquals("计算机科学与技术学院", updated.collegeName());
        assertFalse(updated.enabled());
        assertTrue(service.views(true).stream().anyMatch(item -> item.id().equals(created.id())));
        assertFalse(service.views(false).stream().anyMatch(item -> item.id().equals(created.id())));
    }

    @Test
    void 管理员可以设置与清除学生学院() {
        CollegeView college = service.create(new CollegeRequest("SE", "软件工程系", true, 10));
        StudentCollegeView assigned = service.setStudentCollege(studentId, college.id());
        assertEquals(college.id(), assigned.collegeId());
        assertEquals("软件工程系", assigned.collegeName());

        List<StudentCollegeView> filtered = service.listStudents(null, college.id());
        assertTrue(filtered.stream().anyMatch(item -> item.id().equals(studentId)));

        StudentCollegeView cleared = service.setStudentCollege(studentId, null);
        assertNull(cleared.collegeId());
        StudentCollegeView saved = service.listStudents(null, null).stream()
                .filter(item -> item.id().equals(studentId)).findFirst().orElseThrow();
        assertNull(saved.collegeId());
    }

    @Test
    void 停用学院不能分配给学生() {
        CollegeView college = service.create(new CollegeRequest("OLD", "已停用学院", false, 90));
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.setStudentCollege(studentId, college.id()));
        assertTrue(error.getMessage().contains("未启用"));
    }

    @Test
    void 管理员可以为审核员分配多个学院并查看范围() {
        CollegeView first = service.create(new CollegeRequest("A1", "甲学院", true, 10));
        CollegeView second = service.create(new CollegeRequest("A2", "乙学院", true, 20));
        service.setReviewerColleges(reviewerId, List.of(first.id(), second.id()));

        UserContext.set(reviewerId, "REVIEWER");
        ReviewScopeView scope = service.scope();
        assertTrue(scope.assigned());
        assertEquals(2, scope.colleges().size());

        UserContext.set(adminId, "ADMIN");
        service.setReviewerColleges(reviewerId, List.of(second.id()));
        assertEquals(1, service.collegeIdsOfUser(reviewerId).size());
        assertEquals(second.id(), service.collegeIdsOfUser(reviewerId).getFirst());
    }

    @Test
    void 不能给学生账号分配负责学院() {
        CollegeView college = service.create(new CollegeRequest("B1", "丙学院", true, 10));
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.setReviewerColleges(studentId, List.of(college.id())));
        assertTrue(error.getMessage().contains("学院审核"));
    }

    @Test
    void 未分配学院的审核员范围为空且有提示() {
        UserContext.set(reviewerId, "REVIEWER");
        ReviewScopeView scope = service.scope();
        assertFalse(scope.assigned());
        assertTrue(scope.colleges().isEmpty());
        assertTrue(scope.message().contains("尚未分配负责学院"));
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
