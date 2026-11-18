package cn.edu.sdu.assistant.college.service;

import cn.edu.sdu.assistant.college.dto.CollegeRequest;
import cn.edu.sdu.assistant.college.dto.CollegeUpdateRequest;
import cn.edu.sdu.assistant.college.dto.CollegeView;
import cn.edu.sdu.assistant.college.dto.ReviewerCollegeView;
import cn.edu.sdu.assistant.college.dto.ReviewScopeView;
import cn.edu.sdu.assistant.college.dto.StudentCollegeView;
import cn.edu.sdu.assistant.college.entity.College;
import cn.edu.sdu.assistant.college.entity.UserCollege;
import cn.edu.sdu.assistant.college.mapper.CollegeMapper;
import cn.edu.sdu.assistant.college.mapper.UserCollegeMapper;
import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 学院字典与学生/审核员学院归属：待审范围以“学生学院 ∈ 审核员负责学院”为准。
 */
@Service
@RequiredArgsConstructor
public class CollegeService {
    private final CollegeMapper colleges;
    private final UserCollegeMapper userColleges;
    private final UserMapper users;

    /** 学院列表：includeDisabled=false 时只返回启用学院 */
    public List<College> list(boolean includeDisabled) {
        return colleges.selectList(Wrappers.<College>lambdaQuery()
                .eq(!includeDisabled, College::getEnabled, true)
                .orderByAsc(College::getSortOrder)
                .orderByAsc(College::getId));
    }

    public List<CollegeView> views(boolean includeDisabled) {
        return list(includeDisabled).stream().map(CollegeView::of).toList();
    }

    /** 管理端学院列表：仅管理员可读取未启用学院 */
    public List<CollegeView> adminViews(boolean includeDisabled) {
        UserContext.requireAdmin();
        return views(includeDisabled);
    }

    /** 管理端查看某审核员负责学院：仅管理员 */
    public List<CollegeView> adminCollegesOfUser(Long userId) {
        UserContext.requireAdmin();
        return collegesOfReviewer(userId).stream().map(CollegeView::of).toList();
    }

    @Transactional
    public CollegeView create(CollegeRequest request) {
        UserContext.requireAdmin();
        String code = request.collegeCode().trim().toUpperCase(Locale.ROOT);
        if (colleges.selectCount(Wrappers.<College>lambdaQuery().eq(College::getCollegeCode, code)) > 0) {
            throw new BusinessException("学院编码已存在");
        }
        College college = new College();
        college.setCollegeCode(code);
        college.setCollegeName(request.collegeName().trim());
        college.setEnabled(request.enabled() == null || request.enabled());
        college.setSortOrder(request.sortOrder() == null ? 100 : request.sortOrder());
        colleges.insert(college);
        return CollegeView.of(college);
    }

    @Transactional
    public CollegeView update(Long id, CollegeUpdateRequest request) {
        UserContext.requireAdmin();
        College college = colleges.selectById(id);
        if (college == null) throw new BusinessException("学院不存在");
        college.setCollegeName(request.collegeName().trim());
        college.setEnabled(request.enabled());
        if (request.sortOrder() != null) college.setSortOrder(request.sortOrder());
        college.setUpdatedAt(LocalDateTime.now());
        colleges.updateById(college);
        return CollegeView.of(college);
    }

    /** 学生列表：支持按学号/姓名关键字与学院筛选，供管理员补充学院归属 */
    public List<StudentCollegeView> listStudents(String keyword, Long collegeId) {
        UserContext.requireAdmin();
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        List<User> students = users.selectList(Wrappers.<User>lambdaQuery()
                .eq(User::getRole, "STUDENT")
                .and(kw != null, w -> w.like(User::getStudentNo, kw).or().like(User::getDisplayName, kw))
                .eq(collegeId != null && collegeId > 0, User::getCollegeId, collegeId)
                .isNull(collegeId != null && collegeId < 0, User::getCollegeId)
                .orderByAsc(User::getStudentNo)
                .last("LIMIT 200"));
        Map<Long, College> collegeMap = colleges.selectList(null).stream()
                .collect(Collectors.toMap(College::getId, Function.identity()));
        return students.stream().map(student -> {
            College college = student.getCollegeId() == null ? null : collegeMap.get(student.getCollegeId());
            return new StudentCollegeView(student.getId(), student.getStudentNo(), student.getDisplayName(),
                    student.getCollegeId(), college == null ? null : college.getCollegeName(), student.getCreatedAt());
        }).toList();
    }

    /** 设置学生学院：collegeId 为空表示清除，学生在审核台标记为待补充 */
    @Transactional
    public StudentCollegeView setStudentCollege(Long studentId, Long collegeId) {
        UserContext.requireAdmin();
        User student = users.selectById(studentId);
        if (student == null) throw new BusinessException("学生账号不存在");
        if (!"STUDENT".equals(student.getRole())) throw new BusinessException("只有学生账号可设置所属学院");
        College college = null;
        if (collegeId != null) {
            college = colleges.selectById(collegeId);
            if (college == null || !Boolean.TRUE.equals(college.getEnabled())) {
                throw new BusinessException("学院不存在或未启用");
            }
        }
        users.update(null, Wrappers.<User>lambdaUpdate()
                .eq(User::getId, studentId)
                .set(User::getCollegeId, collegeId));
        return new StudentCollegeView(student.getId(), student.getStudentNo(), student.getDisplayName(),
                collegeId, college == null ? null : college.getCollegeName(), student.getCreatedAt());
    }

    /** 审核员负责的学院集合 */
    public List<College> collegesOfReviewer(Long userId) {
        List<Long> ids = collegeIdsOfUser(userId);
        if (ids.isEmpty()) return List.of();
        List<College> found = colleges.selectBatchIds(ids);
        Map<Long, College> map = found.stream().collect(Collectors.toMap(College::getId, Function.identity()));
        List<College> ordered = new ArrayList<>();
        for (Long id : ids) {
            College college = map.get(id);
            if (college != null) ordered.add(college);
        }
        return ordered;
    }

    /** 读取某个审核员负责的学院 id，按分配顺序返回 */
    public List<Long> collegeIdsOfUser(Long userId) {
        return userColleges.selectList(Wrappers.<UserCollege>lambdaQuery()
                        .eq(UserCollege::getUserId, userId)
                        .orderByAsc(UserCollege::getCollegeId))
                .stream().map(UserCollege::getCollegeId).distinct().toList();
    }

    /** 管理员设置审核员负责学院：全量覆盖 */
    @Transactional
    public List<CollegeView> setReviewerColleges(Long userId, List<Long> collegeIds) {
        UserContext.requireAdmin();
        User reviewer = users.selectById(userId);
        if (reviewer == null) throw new BusinessException("用户不存在");
        if (!"REVIEWER".equals(reviewer.getRole())) throw new BusinessException("仅可为学院审核账号分配负责学院");
        Set<Long> target = collegeIds == null ? new LinkedHashSet<>()
                : new LinkedHashSet<>(collegeIds.stream().filter(java.util.Objects::nonNull).toList());
        if (!target.isEmpty()) {
            Map<Long, College> found = colleges.selectBatchIds(target).stream()
                    .collect(Collectors.toMap(College::getId, Function.identity()));
            for (Long id : target) {
                College college = found.get(id);
                if (college == null || !Boolean.TRUE.equals(college.getEnabled())) {
                    throw new BusinessException("学院不存在或未启用：" + id);
                }
            }
        }
        userColleges.delete(Wrappers.<UserCollege>lambdaQuery().eq(UserCollege::getUserId, userId));
        LocalDateTime now = LocalDateTime.now();
        for (Long collegeId : target) {
            UserCollege relation = new UserCollege();
            relation.setUserId(userId);
            relation.setCollegeId(collegeId);
            relation.setCreatedAt(now);
            userColleges.insert(relation);
        }
        return collegesOfReviewer(userId).stream().map(CollegeView::of).toList();
    }

    /** 全部审核员及其负责学院，供管理员分配参考 */
    public List<ReviewerCollegeView> reviewers() {
        UserContext.requireAdmin();
        List<User> reviewers = users.selectList(Wrappers.<User>lambdaQuery()
                .eq(User::getRole, "REVIEWER")
                .orderByAsc(User::getStudentNo));
        return reviewers.stream().map(reviewer -> new ReviewerCollegeView(
                reviewer.getId(), reviewer.getStudentNo(), reviewer.getDisplayName(),
                collegesOfReviewer(reviewer.getId()).stream().map(CollegeView::of).toList())).toList();
    }

    /** 当前审核账号的学院范围及提示 */
    public ReviewScopeView scope() {
        UserContext.requireReviewer();
        List<College> list = collegesOfReviewer(UserContext.requireUserId());
        boolean assigned = !list.isEmpty();
        return new ReviewScopeView(list.stream().map(CollegeView::of).toList(), assigned,
                assigned ? "待审范围仅包含你负责学院的学生。" : "当前审核账号尚未分配负责学院，待审列表为空，请联系管理员。");
    }

    /** 学生所属学院，未归属或学院已删除时返回 null */
    public College collegeOfStudent(Long studentId) {
        User student = users.selectById(studentId);
        if (student == null || student.getCollegeId() == null) return null;
        return colleges.selectById(student.getCollegeId());
    }
}
