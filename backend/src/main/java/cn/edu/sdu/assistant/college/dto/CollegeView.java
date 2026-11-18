package cn.edu.sdu.assistant.college.dto;

import cn.edu.sdu.assistant.college.entity.College;

/** 学院字典视图 */
public record CollegeView(Long id, String collegeCode, String collegeName, boolean enabled, int sortOrder) {
    public static CollegeView of(College college) {
        return new CollegeView(college.getId(), college.getCollegeCode(), college.getCollegeName(),
                Boolean.TRUE.equals(college.getEnabled()),
                college.getSortOrder() == null ? 0 : college.getSortOrder());
    }
}
