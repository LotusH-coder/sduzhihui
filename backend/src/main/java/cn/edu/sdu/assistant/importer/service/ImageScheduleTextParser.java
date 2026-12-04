package cn.edu.sdu.assistant.importer.service;

import cn.edu.sdu.assistant.importer.dto.CourseScheduleCandidate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 图片 OCR 文本 → 课程候选 的保守结构化解析器。
 *
 * 设计原则：
 *  - 只处理高置信度场景，识别不出完整课程时返回 empty list，由调用方回退到 TEXT 候选
 *  - 支持的 OCR 输出模式：
 *      A) 每行一门课：以"星期X"开头，后跟课程信息（空格分隔），如 "星期一 大学物理 李明 知新楼203 1-16周"
 *      B) 每门课占多行：以"星期X"独占一行起头，后续行依次是课程名/教师/地点/周次，直到下一个"星期X"
 *  - 课程信息块内必须能识别出课程名 + 至少一项（教师/地点/周次）才生成候选，避免误判
 *  - 不解析时间区间（OCR 通常丢失节次列），startTime/endTime 留空由用户在预览页补充
 */
public final class ImageScheduleTextParser {

    private static final Pattern WEEKS = Pattern.compile(".*\\d+\\s*[-—~～至]?\\s*\\d*\\s*周.*");
    private static final Pattern ROOM_CODE = Pattern.compile("^[A-Za-z]?\\d{2,4}(\\s*[-—]\\s*\\d{2,4})?$");
    private static final List<String> LOCATION_WORDS = List.of("楼", "室", "馆", "场", "中心", "校区", "机房", "基地", "学院", "区", "园", "实验室");
    /** 时间区间：08:00-09:50 / 08：00－09：50 */
    private static final Pattern TIME_RANGE = Pattern.compile("^\\d{1,2}\\s*[:：]\\s*\\d{2}\\s*[-—－~～至]\\s*\\d{1,2}\\s*[:：]\\s*\\d{2}$");
    /** 房间号结尾，如 208d / 303-304 */
    private static final Pattern ROOM_TAIL = Pattern.compile(".*\\d{2,4}[A-Za-z]?$");
    /** 表头 token，解析表格文本时需跳过 */
    private static final List<String> HEADER_TOKENS = List.of("时间", "地点", "课程安排", "课程名", "教师", "老师", "周次", "星期", "节次", "教室", "机房");
    /**
     * 常见中文姓氏（百家姓高频部分）。
     * 中文姓名绝大多数为 2-3 字且首字是常见姓氏，而课程名多为 4 字以上或以非姓氏字开头，
     * 用姓氏约束可以有效区分"李明"（教师）与"大学物理""程序设计"（课程名）。
     */
    private static final String COMMON_SURNAMES =
            "李王张刘陈杨黄赵吴周徐孙马朱胡郭何高林罗郑梁谢宋唐许韩冯邓曹彭曾萧田董袁潘于蒋蔡余杜叶程苏魏吕丁任沈姚卢姜崔钟谭陆汪范金石廖贾夏韦付方白邹孟熊秦邱江尹薛闫段雷侯龙史陶黎贺顾毛郝龚邵万钱严覃武戴莫孔向汤";

    private ImageScheduleTextParser() {}

    /**
     * 从 OCR 文本推断学期；文本中识别不到时按当前日期推算学年学期。
     * 支持 "2025-2026-1" 与 "2025-2026学年第一学期" 两种写法。
     */
    public static String detectSemester(String ocrText, LocalDate today) {
        if (ocrText != null && !ocrText.isBlank()) {
            Matcher plain = Pattern.compile("(\\d{4})\\s*[-—]\\s*(\\d{4})\\s*[-—]\\s*([12])").matcher(ocrText);
            if (plain.find()) return plain.group(1) + "-" + plain.group(2) + "-" + plain.group(3);
            Matcher cn = Pattern.compile("(\\d{4})\\s*[-—]\\s*(\\d{4})\\s*学年\\s*第?\\s*([一二])\\s*学期").matcher(ocrText);
            if (cn.find()) {
                String term = "一".equals(cn.group(3)) ? "1" : "2";
                return cn.group(1) + "-" + cn.group(2) + "-" + term;
            }
        }
        // 9-1 月为秋季学期（第 1 学期），2-8 月为春季学期（第 2 学期）
        int year = today.getYear();
        int month = today.getMonthValue();
        int startYear = month >= 9 ? year : year - 1;
        int term = (month >= 9 || month == 1) ? 1 : 2;
        return startYear + "-" + (startYear + 1) + "-" + term;
    }

    /**
     * 尝试把 OCR 文本结构化为课程候选列表。
     * @param ocrText OCR 原始文本（按行返回）
     * @param semester 学期标识（如 2025-2026-1），由调用方传入；解析器不识别学期
     * @return 识别出的课程候选；识别不出任何完整课程时返回 empty list
     */
    public static List<CourseScheduleCandidate> tryParse(String ocrText, String semester) {
        if (ocrText == null || ocrText.isBlank()) return List.of();
        List<String> lines = ocrText.lines().map(String::trim).filter(s -> !s.isBlank()).toList();
        List<CourseScheduleCandidate> result = new ArrayList<>();

        int i = 0;
        while (i < lines.size()) {
            String line = lines.get(i);
            int weekday = leadingWeekday(line);
            if (weekday == 0) { i++; continue; }

            String remainder = stripLeadingWeekday(line);
            List<String> blockLines = new ArrayList<>();
            if (!remainder.isBlank()) {
                // 模式 A：星期X 与课程信息同行，按空白切分
                blockLines.addAll(Arrays.stream(remainder.split("\\s+"))
                        .map(String::trim).filter(s -> !s.isEmpty()).toList());
            } else {
                // 模式 B：星期X 独占一行，收集到下一个 weekday 行之前的所有行
                int j = i + 1;
                while (j < lines.size() && leadingWeekday(lines.get(j)) == 0) {
                    blockLines.add(lines.get(j));
                    j++;
                }
                i = j - 1; // 外层 i++ 后会落到下一个 weekday 行
            }

            CourseScheduleCandidate candidate = buildCandidate(semester, weekday, blockLines, line);
            if (candidate != null) result.add(candidate);
            i++;
        }
        return result;
    }

    /** 行首是否为"星期X/周X/英文星期"，是则返回 1-7，否则返回 0。 */
    private static int leadingWeekday(String line) {
        if (line == null || line.isBlank()) return 0;
        // 取行首第一个空白之前的 token，避免"星期一上午有课"这种描述被误识
        String head = line.stripLeading().split("\\s+", 2)[0];
        // 只接受头几个字符内就出现完整"星期X / 周X / 英文星期"的形态
        // 中文表头通常 2-3 字（星期一/周一），英文 3-9 字
        for (int len = Math.min(head.length(), 9); len >= 2; len--) {
            String prefix = head.substring(0, len);
            int day = ScheduleTableParser.weekday(prefix);
            if (day > 0) return day;
        }
        return 0;
    }

    /** 去掉行首的"星期X/周X/英文星期"前缀，返回剩余部分。 */
    private static String stripLeadingWeekday(String line) {
        String stripped = line.stripLeading();
        String head = stripped.split("\\s+", 2)[0];
        for (int len = Math.min(head.length(), 9); len >= 2; len--) {
            String prefix = head.substring(0, len);
            if (ScheduleTableParser.weekday(prefix) > 0) {
                // 把前缀从原行去掉
                return stripped.substring(stripped.indexOf(prefix) + prefix.length()).strip();
            }
        }
        return line;
    }

    /** 把课程信息块（若干行/若干 token）解析为候选，信息不足时返回 null。 */
    private static CourseScheduleCandidate buildCandidate(String semester, int weekday, List<String> blockLines, String rawText) {
        if (blockLines.isEmpty()) return null;
        String courseName = "";
        String teacher = "";
        String location = "";
        String weeks = "";
        String classNames = "";
        String startTime = "";
        String endTime = "";

        // 先把每个 token 按逗号拆开（表格导出的课表常见"课程,班级,周次,教师"写法），再逐个归类
        List<String> tokens = new ArrayList<>();
        for (String line : blockLines) {
            if (line == null || line.isBlank()) continue;
            for (String part : line.split("[,，、]")) {
                if (!part.isBlank()) tokens.add(part.trim());
            }
        }

        for (String token : tokens) {
            if (HEADER_TOKENS.contains(token)) continue;
            // 时间区间：拆出开始/结束
            String clock = token.replace("：", ":").replaceAll("[—－~～至]", "-");
            if (TIME_RANGE.matcher(clock).matches()) {
                String[] parts = clock.split("-");
                if (parts.length == 2) {
                    startTime = normalizeClock(parts[0]);
                    endTime = normalizeClock(parts[1]);
                }
                continue;
            }
            if (weeks.isEmpty() && isWeeks(token)) { weeks = token; continue; }
            if (location.isEmpty() && isLocation(token)) { location = token; continue; }
            if (teacher.isEmpty() && isTeacher(token)) { teacher = token; continue; }
            if (classNames.isEmpty() && (token.contains("班") || token.contains("级") || token.contains("专业"))) {
                classNames = token;
                continue;
            }
            // 课程名：第一个既非时间、周次、地点、教师、表头的 token
            if (courseName.isEmpty()) { courseName = token; continue; }
            if (teacher.isEmpty()) teacher = token;
        }

        // 必须至少有课程名 + （教师/地点/周次 之一），否则视为识别失败
        if (courseName.isBlank()) return null;
        if (teacher.isBlank() && location.isBlank() && weeks.isBlank()) return null;

        String weekType = WeekTypeParser.parse(weeks);
        return new CourseScheduleCandidate(semester, weekday, startTime, endTime, location, courseName,
                classNames, weeks, weekType, teacher, "COURSE", rawText);
    }

    /** 把 8:00 / 08:00 统一成 HH:mm */
    private static String normalizeClock(String value) {
        String[] p = value.trim().split(":");
        if (p.length != 2) return value.trim();
        try {
            return String.format("%02d:%02d", Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()));
        } catch (NumberFormatException e) {
            return value.trim();
        }
    }

    private static boolean isWeeks(String token) {
        return token.contains("周") && (WEEKS.matcher(token).matches() || token.contains("单") || token.contains("双"));
    }

    private static boolean isLocation(String token) {
        if (token.length() > 24) return false; // 课程名通常不会这么长，避免误判
        if (ROOM_CODE.matcher(token.replace(" ", "")).matches()) return true;
        if (LOCATION_WORDS.stream().anyMatch(token::contains)) return true;
        // 数字结尾的房间号（如 208d、303-304、实验303-304）
        return ROOM_TAIL.matcher(token).matches() && token.chars().anyMatch(Character::isDigit);
    }

    /**
     * 判断是否为教师姓名：显式带"老师/教授"后缀，或 2-3 字且首字为常见姓氏。
     * 不用"任意 2-4 字中文"是因为"大学物理""程序设计"这类 4 字课程名会被误判。
     */
    private static boolean isTeacher(String token) {
        if (token.contains("老师") || token.contains("教授")) return true;
        if (token.length() < 2 || token.length() > 3) return false;
        if (!token.chars().allMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN)) {
            return false;
        }
        return COMMON_SURNAMES.indexOf(token.charAt(0)) >= 0;
    }
}
