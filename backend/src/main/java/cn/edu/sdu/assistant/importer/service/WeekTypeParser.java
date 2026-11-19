package cn.edu.sdu.assistant.importer.service;

/**
 * 周次类型解析：从 "单周/双周/每周/隔周/1-16周" 等文本提取 weekType。
 * 返回值：ALL（每周）、ODD（单周）、EVEN（双周）、UNKNOWN（无法确定，需人工确认）。
 */
public final class WeekTypeParser {

    private WeekTypeParser() {}

    public static String parse(String weeks) {
        if (weeks == null) return "ALL";
        String text = weeks.replace(" ", "").trim();
        if (text.isBlank()) return "ALL";
        if (text.contains("单周") || text.contains("奇数周")) return "ODD";
        if (text.contains("双周") || text.contains("偶数周")) return "EVEN";
        // "隔周" 单独出现无法判断是单周还是双周，标记 UNKNOWN 让用户确认
        if (text.equals("隔周") || text.equals("隔周上") || text.equals("隔周下")) return "UNKNOWN";
        // 明确写了 "每周" 或 "第X周" 列表，都是每周都有
        if (text.contains("每周") || text.contains("全周")) return "ALL";
        // "1-16周" 这种范围表达，默认 ALL
        if (text.matches(".*\\d.*周.*")) return "ALL";
        return "ALL";
    }
}
