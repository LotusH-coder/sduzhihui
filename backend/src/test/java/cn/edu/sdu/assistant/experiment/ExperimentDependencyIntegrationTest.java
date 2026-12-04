package cn.edu.sdu.assistant.experiment;

import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.course.entity.Course;
import cn.edu.sdu.assistant.course.mapper.CourseMapper;
import cn.edu.sdu.assistant.experiment.entity.ExperimentDependency;
import cn.edu.sdu.assistant.experiment.entity.ExperimentProject;
import cn.edu.sdu.assistant.experiment.entity.ExperimentTask;
import cn.edu.sdu.assistant.experiment.mapper.ExperimentDependencyMapper;
import cn.edu.sdu.assistant.experiment.mapper.ExperimentProjectMapper;
import cn.edu.sdu.assistant.experiment.mapper.ExperimentTaskMapper;
import cn.edu.sdu.assistant.experiment.service.ExperimentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import java.time.LocalDateTime;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 实验依赖校验：重复边、环、缺省 relationType。真实读写数据库，事务结束回滚。 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ExperimentDependencyIntegrationTest {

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

    @Autowired private ExperimentService service;
    @Autowired private CourseMapper courses;
    @Autowired private ExperimentProjectMapper projects;
    @Autowired private ExperimentTaskMapper tasks;
    @Autowired private ExperimentDependencyMapper dependencies;

    private Long projectId;
    private Long taskA;
    private Long taskB;
    private Long taskC;

    @BeforeEach
    void setUp() {
        UserContext.set(1L, "STUDENT");
        Course course = new Course();
        course.setUserId(1L);
        course.setCourseName("依赖测试课" + System.nanoTime());
        courses.insert(course);
        ExperimentProject project = new ExperimentProject();
        project.setUserId(1L);
        project.setCourseId(course.getId());
        project.setName("依赖测试项目");
        projects.insert(project);
        projectId = project.getId();
        taskA = insertTask("A");
        taskB = insertTask("B");
        taskC = insertTask("C");
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private Long insertTask(String name) {
        ExperimentTask task = new ExperimentTask();
        task.setProjectId(projectId);
        task.setName(name);
        task.setStatus("TODO");
        task.setCreatedAt(LocalDateTime.now());
        tasks.insert(task);
        return task.getId();
    }

    private ExperimentDependency dep(Long from, Long to, String type) {
        ExperimentDependency d = new ExperimentDependency();
        d.setFromTaskId(from);
        d.setToTaskId(to);
        d.setRelationType(type);
        return d;
    }

    @Test
    void 缺少relationType时默认PRECEDES且可创建() {
        ExperimentDependency saved = service.addDependency(dep(taskA, taskB, null));
        assertEquals("PRECEDES", saved.getRelationType());
    }

    @Test
    void 重复依赖被拒绝() {
        service.addDependency(dep(taskA, taskB, "PRECEDES"));
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.addDependency(dep(taskA, taskB, "PRECEDES")));
        assertTrue(error.getMessage().contains("已存在"));
    }

    @Test
    void 循环依赖被拒绝() {
        service.addDependency(dep(taskA, taskB, "PRECEDES"));
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.addDependency(dep(taskB, taskA, "PRECEDES")));
        assertTrue(error.getMessage().contains("循环"));
    }

    @Test
    void 无环的多条依赖仍可创建() {
        service.addDependency(dep(taskA, taskB, "PRECEDES"));
        service.addDependency(dep(taskB, taskC, "PRECEDES"));
        service.addDependency(dep(taskA, taskC, "RELATED"));
        assertEquals(3, dependencies.selectList(Wrappers.<ExperimentDependency>lambdaQuery()
                .in(ExperimentDependency::getFromTaskId, java.util.List.of(taskA, taskB, taskC))).size());
    }
}
