package cn.edu.sdu.assistant.college.dto;

import java.util.List;

/** 审核员及其负责的学院，供管理员分配学院时查看 */
public record ReviewerCollegeView(Long id, String studentNo, String displayName, List<CollegeView> colleges) {
}
