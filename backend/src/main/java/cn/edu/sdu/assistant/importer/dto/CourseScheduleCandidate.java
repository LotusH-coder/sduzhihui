package cn.edu.sdu.assistant.importer.dto;

/**
 * 课程/实验安排候选：从长表或网格课表解析而来，两阶段导入中为第一阶段产物。
 * weekType 候选值：ALL（每周）、ODD（单周）、EVEN（双周）；
 * 解析器无法确定时留空或 ALL，由人工确认时调整。
 */
public record CourseScheduleCandidate(
        String semester, Integer weekday, String startTime, String endTime,
        String location, String courseName, String classNames,
        String weeks, String weekType, String teachers,
        String scheduleType, String rawText) {
    /** 兼容旧调用方：默认 weekType 为 ALL */
    public CourseScheduleCandidate(String semester, Integer weekday, String startTime, String endTime,
                                   String location, String courseName, String classNames,
                                   String weeks, String teachers,
                                   String scheduleType, String rawText) {
        this(semester, weekday, startTime, endTime, location, courseName, classNames,
                weeks, "ALL", teachers, scheduleType, rawText);
    }
}
