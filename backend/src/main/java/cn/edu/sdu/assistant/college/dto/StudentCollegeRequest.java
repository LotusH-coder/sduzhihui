package cn.edu.sdu.assistant.college.dto;

/** 设置学生学院：collegeId 为空表示清除归属（标记为待补充） */
public record StudentCollegeRequest(Long collegeId) {
}
