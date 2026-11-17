package cn.edu.sdu.assistant.importer.dto;
public record CourseScheduleCandidate(String semester,Integer weekday,String startTime,String endTime,String location,String courseName,String classNames,String weeks,String teachers,String scheduleType,String rawText) {}

