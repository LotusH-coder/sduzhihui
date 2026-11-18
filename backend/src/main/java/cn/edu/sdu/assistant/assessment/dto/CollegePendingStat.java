package cn.edu.sdu.assistant.assessment.dto;

/** 单一学院的待审统计 */
public record CollegePendingStat(Long collegeId, String collegeName, int pending, int assigned, int unassigned) {
}
