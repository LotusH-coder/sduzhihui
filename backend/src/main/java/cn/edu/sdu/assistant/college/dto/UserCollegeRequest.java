package cn.edu.sdu.assistant.college.dto;

import java.util.List;

/** 设置审核员负责的学院集合：传空集合表示取消全部负责学院 */
public record UserCollegeRequest(List<Long> collegeIds) {
}
