package cn.edu.sdu.assistant.importer.dto;

/** 学生名单导入的候选人：学号、姓名与名单中的学院名称（可空） */
public record StudentRosterCandidate(String studentNo, String displayName, String collegeName, Long collegeId) {
}
