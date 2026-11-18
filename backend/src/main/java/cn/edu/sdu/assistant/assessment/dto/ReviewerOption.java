package cn.edu.sdu.assistant.assessment.dto;

import java.util.List;

/** 可转交/分配的审核员：仅包含与当前审核账号有共同负责学院的审核员 */
public record ReviewerOption(Long id, String studentNo, String displayName, List<Long> collegeIds) {
}
