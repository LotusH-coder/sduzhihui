package cn.edu.sdu.assistant.user.service;

import cn.edu.sdu.assistant.college.entity.College;
import cn.edu.sdu.assistant.college.entity.UserCollege;
import cn.edu.sdu.assistant.college.mapper.CollegeMapper;
import cn.edu.sdu.assistant.college.mapper.UserCollegeMapper;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 开发环境演示账号：仅在 app.bootstrap-demo-user=true 时创建。
 * 学生 2024000000 / 学院审核 8888000000 / 管理员 9999000000，密码均为 Sdu@2026。
 */
@Component
@RequiredArgsConstructor
public class DemoUserInitializer implements CommandLineRunner {
    private final UserMapper mapper;
    private final CollegeMapper colleges;
    private final UserCollegeMapper userColleges;
    private final AuthService authService;
    @Value("${app.bootstrap-demo-user:true}")
    private boolean enabled;

    private static final String DEMO_STUDENT = "2024000000";
    private static final String DEMO_REVIEWER = "8888000000";
    private static final String DEMO_ADMIN = "9999000000";
    private static final String DEMO_COLLEGE_CODE = "SOFTWARE";

    public void run(String... args) {
        if (!enabled) return;
        ensureUser(DEMO_STUDENT, "开发同学", "STUDENT");
        ensureUser(DEMO_REVIEWER, "学院审核员", "REVIEWER");
        ensureUser(DEMO_ADMIN, "系统管理员", "ADMIN");
        assignDemoCollege();
    }

    private void ensureUser(String studentNo, String displayName, String role) {
        if (mapper.selectCount(Wrappers.<User>lambdaQuery().eq(User::getStudentNo, studentNo)) > 0) return;
        User user = new User();
        user.setStudentNo(studentNo);
        user.setDisplayName(displayName);
        user.setRole(role);
        user.setPasswordHash(authService.encode("Sdu@2026"));
        user.setStatus("ACTIVE");
        mapper.insert(user);
    }

    /** 演示学生归属软件学院；演示审核员负责软件学院，便于开发环境直接走通审核链路 */
    private void assignDemoCollege() {
        College college = colleges.selectOne(Wrappers.<College>lambdaQuery()
                .eq(College::getCollegeCode, DEMO_COLLEGE_CODE).last("LIMIT 1"));
        if (college == null) return;
        User student = mapper.selectOne(Wrappers.<User>lambdaQuery()
                .eq(User::getStudentNo, DEMO_STUDENT).last("LIMIT 1"));
        if (student != null && student.getCollegeId() == null) {
            mapper.update(null, Wrappers.<User>lambdaUpdate()
                    .eq(User::getId, student.getId())
                    .set(User::getCollegeId, college.getId()));
        }
        User reviewer = mapper.selectOne(Wrappers.<User>lambdaQuery()
                .eq(User::getStudentNo, DEMO_REVIEWER).last("LIMIT 1"));
        if (reviewer != null && userColleges.selectCount(Wrappers.<UserCollege>lambdaQuery()
                .eq(UserCollege::getUserId, reviewer.getId())
                .eq(UserCollege::getCollegeId, college.getId())) == 0) {
            UserCollege relation = new UserCollege();
            relation.setUserId(reviewer.getId());
            relation.setCollegeId(college.getId());
            relation.setCreatedAt(LocalDateTime.now());
            userColleges.insert(relation);
        }
    }
}
