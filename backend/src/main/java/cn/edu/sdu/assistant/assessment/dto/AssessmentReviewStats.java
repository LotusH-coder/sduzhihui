package cn.edu.sdu.assistant.assessment.dto;

import java.util.List;

/** 学院审核台统计：负责学院范围内的待审总数、已分配/未分配与学院分布 */
public record AssessmentReviewStats(int pending, int assigned, int unassigned,
                                    int reviewerCount, List<CollegePendingStat> colleges) {
}
