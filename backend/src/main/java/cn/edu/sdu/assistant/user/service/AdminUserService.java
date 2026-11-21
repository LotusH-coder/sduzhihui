package cn.edu.sdu.assistant.user.service;

import cn.edu.sdu.assistant.college.entity.College;
import cn.edu.sdu.assistant.college.mapper.CollegeMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.user.dto.AdminUserCreateRequest;
import cn.edu.sdu.assistant.user.dto.AdminUserStatusRequest;
import cn.edu.sdu.assistant.user.dto.AdminUserView;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 管理端学生账号：新增、检索与启用/停用 */
@Service
@RequiredArgsConstructor
public class AdminUserService {
    private static final String ROLE_STUDENT = "STUDENT";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_DISABLED = "DISABLED";

    private final UserMapper users;
    private final CollegeMapper colleges;
    private final AuthService authService;

    /** 学生账号列表：支持学号/姓名关键字、角色与学院筛选 */
    public List<AdminUserView> list(String keyword, String role, Long collegeId) {
        UserContext.requireAdmin();
        String kw = trim(keyword);
        String roleFilter = trim(role);
        List<User> found = users.selectList(Wrappers.<User>lambdaQuery()
                .eq(roleFilter != null, User::getRole, roleFilter)
                .and(kw != null, w -> w.like(User::getStudentNo, kw).or().like(User::getDisplayName, kw))
                .eq(collegeId != null && collegeId > 0, User::getCollegeId, collegeId)
                .orderByAsc(User::getStudentNo)
                .last("LIMIT 300"));
        Map<Long, College> collegeMap = colleges.selectList(null).stream()
                .collect(Collectors.toMap(College::getId, Function.identity()));
        return found.stream().map(user -> view(user, collegeMap)).toList();
    }

    /** 新增学生账号：默认启用，密码使用 BCrypt 加密 */
    @Transactional
    public AdminUserView createStudent(AdminUserCreateRequest request) {
        UserContext.requireAdmin();
        String studentNo = request.studentNo().trim();
        if (users.selectCount(Wrappers.<User>lambdaQuery().eq(User::getStudentNo, studentNo)) > 0) {
            throw new BusinessException("该学号已存在");
        }
        College college = colleges.selectById(request.collegeId());
        if (college == null || !Boolean.TRUE.equals(college.getEnabled())) {
            throw new BusinessException("学院不存在或未启用");
        }
        User user = new User();
        user.setStudentNo(studentNo);
        user.setDisplayName(request.displayName().trim());
        user.setRole(ROLE_STUDENT);
        user.setCollegeId(college.getId());
        user.setPasswordHash(authService.encode(request.password()));
        user.setStatus(STATUS_ACTIVE);
        user.setCreatedAt(LocalDateTime.now());
        users.insert(user);
        return view(user, Map.of(college.getId(), college));
    }

    /** 启用或停用学生账号：停用后该账号无法登录 */
    @Transactional
    public AdminUserView updateStatus(Long id, AdminUserStatusRequest request) {
        UserContext.requireAdmin();
        User user = users.selectById(id);
        if (user == null) throw new BusinessException("用户不存在");
        if (!ROLE_STUDENT.equals(user.getRole())) throw new BusinessException("仅支持启停学生账号");
        if (id.equals(UserContext.requireUserId())) throw new BusinessException("不能停用当前登录账号");
        String status = request.status() == null ? "" : request.status().trim().toUpperCase(Locale.ROOT);
        if (!STATUS_ACTIVE.equals(status) && !STATUS_DISABLED.equals(status)) {
            throw new BusinessException("状态仅支持启用或停用");
        }
        users.update(null, Wrappers.<User>lambdaUpdate()
                .eq(User::getId, id)
                .set(User::getStatus, status));
        user.setStatus(status);
        return view(user, colleges.selectList(null).stream()
                .collect(Collectors.toMap(College::getId, Function.identity())));
    }

    private AdminUserView view(User user, Map<Long, College> collegeMap) {
        College college = user.getCollegeId() == null ? null : collegeMap.get(user.getCollegeId());
        return new AdminUserView(user.getId(), user.getStudentNo(), user.getDisplayName(), user.getRole(),
                user.getCollegeId(), college == null ? null : college.getCollegeName(),
                user.getStatus() == null ? STATUS_ACTIVE : user.getStatus(), user.getCreatedAt());
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
