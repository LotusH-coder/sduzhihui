package cn.edu.sdu.assistant.academic.dto;

import cn.edu.sdu.assistant.academic.entity.CurriculumCourse;
import cn.edu.sdu.assistant.academic.entity.CurriculumPlan;
import cn.edu.sdu.assistant.academic.entity.CurriculumRequirement;

import java.util.List;

public record PlanDetailView(
        CurriculumPlan plan,
        List<CurriculumRequirement> requirements,
        List<CurriculumCourse> limitedCourses
) {
}
