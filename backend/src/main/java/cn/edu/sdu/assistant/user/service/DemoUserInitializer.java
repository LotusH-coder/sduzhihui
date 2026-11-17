package cn.edu.sdu.assistant.user.service;
import cn.edu.sdu.assistant.user.entity.User; import cn.edu.sdu.assistant.user.mapper.UserMapper; import com.baomidou.mybatisplus.core.toolkit.Wrappers; import lombok.RequiredArgsConstructor; import org.springframework.beans.factory.annotation.Value; import org.springframework.boot.CommandLineRunner; import org.springframework.stereotype.Component;
@Component @RequiredArgsConstructor
public class DemoUserInitializer implements CommandLineRunner {
    private final UserMapper mapper; private final AuthService authService; @Value("${app.bootstrap-demo-user:true}") private boolean enabled;
    /** 演示账号：学生 2024000000 / 学院审核 8888000000，密码均为 Sdu@2026 */
    private static final String DEMO_STUDENT = "2024000000"; private static final String DEMO_REVIEWER = "8888000000";
    public void run(String... args){
        if(!enabled) return;
        if(mapper.selectCount(Wrappers.<User>lambdaQuery().eq(User::getStudentNo,DEMO_STUDENT))==0){
            User u=new User();u.setStudentNo(DEMO_STUDENT);u.setDisplayName("开发同学");u.setRole("STUDENT");u.setPasswordHash(authService.encode("Sdu@2026"));u.setStatus("ACTIVE");mapper.insert(u);
        }
        if(mapper.selectCount(Wrappers.<User>lambdaQuery().eq(User::getStudentNo,DEMO_REVIEWER))==0){
            User r=new User();r.setStudentNo(DEMO_REVIEWER);r.setDisplayName("学院审核员");r.setRole("REVIEWER");r.setPasswordHash(authService.encode("Sdu@2026"));r.setStatus("ACTIVE");mapper.insert(r);
        }
    }
}
