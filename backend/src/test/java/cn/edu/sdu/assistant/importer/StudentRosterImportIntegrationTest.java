package cn.edu.sdu.assistant.importer;

import cn.edu.sdu.assistant.college.entity.College;
import cn.edu.sdu.assistant.college.mapper.CollegeMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.importer.entity.DataImportBatch;
import cn.edu.sdu.assistant.importer.entity.DataImportCandidate;
import cn.edu.sdu.assistant.importer.mapper.DataImportBatchMapper;
import cn.edu.sdu.assistant.importer.mapper.DataImportCandidateMapper;
import cn.edu.sdu.assistant.importer.service.ImportService;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学生名单导入确认集成测试：真实读写数据库，测试事务结束后自动回滚。
 * 覆盖：管理员确认学院写回学生账号、未知学生/未选学院/停用学院拦截、越权与类型校验。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StudentRosterImportIntegrationTest {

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
    private ImportService service;
    @Autowired
    private DataImportBatchMapper batches;
    @Autowired
    private DataImportCandidateMapper candidates;
    @Autowired
    private CollegeMapper colleges;
    @Autowired
    private UserMapper users;
    @Autowired
    private ObjectMapper json;

    private Long adminId;
    private Long studentId;
    private DataImportBatch batch;
    private College college;

    @BeforeEach
    void setUp() {
        adminId = insertUser("ADMIN");
        studentId = insertUser("STUDENT");
        User user = users.selectById(studentId);
        college = insertCollege("名单测试学院", true);
        batch = insertBatch(adminId);
        UserContext.set(adminId, "ADMIN");
        assertNotNull(user);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 管理员确认后写回学生学院并标记已确认() throws Exception {
        String studentNo = users.selectById(studentId).getStudentNo();
        DataImportCandidate candidate = insertCandidate(batch, "STUDENT_ROSTER", "NEEDS_COLLEGE",
                "{\"studentNo\":\"" + studentNo + "\",\"displayName\":\"集成测试STUDENT\"," +
                        "\"collegeName\":\"名单测试学院\",\"collegeId\":null}");

        var view = service.confirmStudentCollege(candidate.getId(), college.getId());

        assertEquals(college.getId(), view.collegeId());
        assertEquals("名单测试学院", view.collegeName());
        assertEquals(college.getId(), users.selectById(studentId).getCollegeId());
        DataImportCandidate saved = candidates.selectById(candidate.getId());
        assertEquals("CONFIRMED", saved.getStatus());
        assertTrue(saved.getParsedJson().contains("collegeId"));
        assertEquals(college.getId().longValue(), json.readTree(saved.getParsedJson()).get("collegeId").asLong());
    }

    @Test
    void 名单中学院已匹配时可不传学院直接确认() throws Exception {
        String studentNo = users.selectById(studentId).getStudentNo();
        DataImportCandidate candidate = insertCandidate(batch, "STUDENT_ROSTER", "PENDING",
                "{\"studentNo\":\"" + studentNo + "\",\"displayName\":\"集成测试STUDENT\"," +
                        "\"collegeName\":\"名单测试学院\",\"collegeId\":" + college.getId() + "}");

        service.confirmStudentCollege(candidate.getId(), null);

        assertEquals(college.getId(), users.selectById(studentId).getCollegeId());
        assertEquals("CONFIRMED", candidates.selectById(candidate.getId()).getStatus());
    }

    @Test
    void 未知学院且未选择学院时拒绝确认() {
        String studentNo = users.selectById(studentId).getStudentNo();
        DataImportCandidate candidate = insertCandidate(batch, "STUDENT_ROSTER", "NEEDS_COLLEGE",
                "{\"studentNo\":\"" + studentNo + "\",\"displayName\":\"集成测试STUDENT\"," +
                        "\"collegeName\":\"不存在学院\",\"collegeId\":null}");

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmStudentCollege(candidate.getId(), null));
        assertTrue(error.getMessage().contains("请选择学院"));
        assertEquals("NEEDS_COLLEGE", candidates.selectById(candidate.getId()).getStatus());
    }

    @Test
    void 学生账号不存在时拒绝确认() {
        DataImportCandidate candidate = insertCandidate(batch, "STUDENT_ROSTER", "STUDENT_NOT_FOUND",
                "{\"studentNo\":\"9999999999\",\"displayName\":\"查无此人\"," +
                        "\"collegeName\":\"名单测试学院\",\"collegeId\":" + college.getId() + "}");

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmStudentCollege(candidate.getId(), college.getId()));
        assertTrue(error.getMessage().contains("学生账号不存在"));
        assertEquals("STUDENT_NOT_FOUND", candidates.selectById(candidate.getId()).getStatus());
    }

    @Test
    void 停用学院不能通过名单确认() {
        College disabled = insertCollege("停用学院", false);
        String studentNo = users.selectById(studentId).getStudentNo();
        DataImportCandidate candidate = insertCandidate(batch, "STUDENT_ROSTER", "NEEDS_COLLEGE",
                "{\"studentNo\":\"" + studentNo + "\",\"displayName\":\"集成测试STUDENT\"," +
                        "\"collegeName\":\"停用学院\",\"collegeId\":null}");

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmStudentCollege(candidate.getId(), disabled.getId()));
        assertTrue(error.getMessage().contains("未启用"));
    }

    @Test
    void 学生不能确认名单学院() {
        String studentNo = users.selectById(studentId).getStudentNo();
        DataImportCandidate candidate = insertCandidate(batch, "STUDENT_ROSTER", "NEEDS_COLLEGE",
                "{\"studentNo\":\"" + studentNo + "\",\"displayName\":\"集成测试STUDENT\"," +
                        "\"collegeName\":\"名单测试学院\",\"collegeId\":null}");
        UserContext.set(studentId, "STUDENT");

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmStudentCollege(candidate.getId(), college.getId()));
        assertTrue(error.getMessage().contains("管理员"));
    }

    @Test
    void 确认非学生名单候选会被拒绝() {
        DataImportCandidate candidate = insertCandidate(batch, "GRADE", "PENDING", "{}");
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.confirmStudentCollege(candidate.getId(), college.getId()));
        assertTrue(error.getMessage().contains("不是学生名单"));
    }

    private DataImportBatch insertBatch(Long userId) {
        DataImportBatch entity = new DataImportBatch();
        entity.setUserId(userId);
        entity.setAttachmentId(987654322L);
        entity.setImportType("STUDENT_ROSTER");
        entity.setDetectedType("STUDENT_ROSTER");
        entity.setFileName("student-roster-test.xlsx");
        entity.setStatus("PENDING_CONFIRMATION");
        entity.setTotalRows(1);
        entity.setValidRows(1);
        batches.insert(entity);
        return entity;
    }

    private DataImportCandidate insertCandidate(DataImportBatch owner, String type, String status, String parsedJson) {
        DataImportCandidate entity = new DataImportCandidate();
        entity.setBatchId(owner.getId());
        entity.setUserId(owner.getUserId());
        entity.setRowNo(1);
        entity.setSourceSheet("Sheet1");
        entity.setCandidateType(type);
        entity.setRawJson("{}");
        entity.setParsedJson(parsedJson);
        entity.setStatus(status);
        candidates.insert(entity);
        return entity;
    }

    private College insertCollege(String name, boolean enabled) {
        College entity = new College();
        entity.setCollegeCode("T" + System.nanoTime() + ThreadLocalRandom.current().nextInt(100, 999));
        entity.setCollegeName(name);
        entity.setEnabled(enabled);
        entity.setSortOrder(99);
        colleges.insert(entity);
        return entity;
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
