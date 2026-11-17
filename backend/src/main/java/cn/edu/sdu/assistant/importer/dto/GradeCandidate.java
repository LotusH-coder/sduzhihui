package cn.edu.sdu.assistant.importer.dto;

import java.math.BigDecimal;

/** 成绩表逐行解析结果。只保留表格中真实出现的原始分数与原始绩点，是否通过由用户确认。 */
public record GradeCandidate(String courseCode, String courseName, String semester,
                             BigDecimal credit, BigDecimal score, BigDecimal gradePoint,
                             Boolean passed, Boolean includedInGpa) {}
