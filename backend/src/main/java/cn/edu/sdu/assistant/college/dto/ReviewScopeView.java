package cn.edu.sdu.assistant.college.dto;

import java.util.List;

/** 审核台的学院范围：未分配学院时 assigned=false 并给出提示 */
public record ReviewScopeView(List<CollegeView> colleges, boolean assigned, String message) {
}
