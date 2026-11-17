package cn.edu.sdu.assistant.information.service;

import cn.edu.sdu.assistant.information.dto.ExtractedInformation;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 规则抽取器：在没有配置 AI 服务时也是唯一抽取来源。
 * 所有时间字段都只作为“待确认”建议，不能直接当成正式截止时间。
 * 抽取字段同时记录命中的原文片段证据，供用户在详情中核对。
 */
@Component
public class InformationExtractor {

    private static final Pattern DATE = Pattern.compile(
            "(?:(20\\d{2})\\s*[年./-]\\s*)?(?<!\\d)(\\d{1,2})\\s*[月./-]\\s*(\\d{1,2})\\s*日?");
    private static final Pattern TIME = Pattern.compile("(?<!\\d)(\\d{1,2})\\s*[:：]\\s*(\\d{2})");
    private static final Pattern LOCATION = Pattern.compile(
            "(?:活动地点|举办地点|会议地点|地点)\\s*[:：]\\s*([^\\s，。；、\\n]{2,40})");
    private static final Pattern AUDIENCE = Pattern.compile(
            "(?:面向对象|参与对象|参加对象|活动对象|参加人员|面向)\\s*[:：]?\\s*([^\\n。；]{2,60})");
    private static final Pattern MATERIALS = Pattern.compile(
            "(?:材料要求|报名材料|提交材料|需提交|携带材料|报送材料)\\s*[:：]?\\s*([^\\n。]{2,120})");

    public ExtractedInformation extract(String fallbackTitle, String content, String publisher, LocalDateTime publishedAt) {
        String text = normalize(content);
        LocalDateTime reference = publishedAt == null ? LocalDateTime.now() : publishedAt;
        String title = fallbackTitle == null || fallbackTitle.isBlank() ? firstLine(text) : fallbackTitle.trim();
        MatchDate deadlineMatch = findDeadline(text, reference);
        LocalDateTime deadline = deadlineMatch == null ? null : deadlineMatch.value();
        MatchDate activityStartMatch = dateAfter(text, "活动时间", 50, reference);
        if (activityStartMatch == null) activityStartMatch = dateAfter(text, "举办时间", 50, reference);
        if (activityStartMatch == null) activityStartMatch = dateAfter(text, "开展时间", 50, reference);
        LocalDateTime activityStart = activityStartMatch == null ? null : activityStartMatch.value();
        LocalDateTime activityEnd = null;
        if (activityStart != null) {
            List<LocalDateTime> dates = allDates(text, reference);
            activityEnd = dates.stream().filter(d -> d.isAfter(activityStart)).findFirst().orElse(null);
        }
        MatchValue location = matchValue(LOCATION, text);
        MatchValue audience = matchValue(AUDIENCE, text);
        MatchValue materials = matchValue(MATERIALS, text);
        String summary = text.length() <= 160 ? text : text.substring(0, 160) + "…";
        int filled = 0;
        for (Object value : new Object[]{deadline, activityStart, location, audience, materials}) {
            if (value != null) filled++;
        }
        BigDecimal confidence = BigDecimal.valueOf(Math.min(0.60, 0.30 + filled * 0.05));
        Map<String, String> evidence = new LinkedHashMap<>();
        if (deadlineMatch != null) evidence.put("报名截止", snippet(text, deadlineMatch.start(), deadlineMatch.end()));
        if (activityStartMatch != null) evidence.put("活动开始", snippet(text, activityStartMatch.start(), activityStartMatch.end()));
        if (location != null) evidence.put("地点", location.snippet());
        if (audience != null) evidence.put("面向对象", audience.snippet());
        if (materials != null) evidence.put("材料要求", materials.snippet());
        return new ExtractedInformation(title, publisher, detectCategory(title + " " + text),
                activityStart, activityEnd, deadline,
                location == null ? null : location.value(),
                audience == null ? null : audience.value(),
                materials == null ? null : materials.value(),
                summary, confidence, evidence);
    }

    public String detectCategory(String text) {
        String value = text == null ? "" : text;
        if (value.matches("(?s).*(讲座|报告会|学术报告|论坛|沙龙|宣讲会).*")) return "LECTURE";
        if (value.matches("(?s).*(竞赛|大赛|比赛|挑战赛|选拔赛).*")) return "COMPETITION";
        if (value.matches("(?s).*(招聘|选聘|招募|纳新|招新|实习).*")) return "RECRUIT";
        if (value.matches("(?s).*(志愿|义工|公益).*")) return "VOLUNTEER";
        if (value.matches("(?s).*(奖学金|助学金|资助|评优|评奖).*")) return "SCHOLARSHIP";
        if (value.matches("(?s).*(培训|课程|工作坊|训练营).*")) return "TRAINING";
        if (value.matches("(?s).*(会议|座谈会|研讨会|例会).*")) return "MEETING";
        if (value.matches("(?s).*(考试|补考|缓考|选课|退课|补退选|学分).*")) return "ACADEMIC";
        return "NOTICE";
    }

    public String normalize(String value) {
        if (value == null) return "";
        return value.replace('\u00A0', ' ').replace("\r", "\n")
                .replaceAll("[ \\t]+", " ").replaceAll("\\n{2,}", "\n").trim();
    }

    private MatchDate findDeadline(String text, LocalDateTime reference) {
        List<MatchDate> dates = matches(text, reference);
        if (dates.isEmpty()) return null;
        for (MatchDate match : dates) {
            String before = text.substring(Math.max(0, match.start - 30), match.start);
            if (before.contains("截止") || before.contains("截至")) return match;
        }
        for (MatchDate match : dates) {
            String after = text.substring(match.end, Math.min(text.length(), match.end + 15));
            if (after.contains("前") || after.contains("之前") || after.contains("以前")) return match;
        }
        for (MatchDate match : dates) {
            String before = text.substring(Math.max(0, match.start - 20), match.start);
            if (before.matches("(?s).*(报名|申请|提交|报送|申报).*")) return match;
        }
        return null;
    }

    /** 在关键词后的一小段窗口内找第一个日期，返回全文坐标，便于生成证据片段 */
    private MatchDate dateAfter(String text, String keyword, int window, LocalDateTime reference) {
        int index = text.indexOf(keyword);
        if (index < 0) return null;
        String sub = text.substring(index, Math.min(text.length(), index + keyword.length() + window));
        List<MatchDate> matches = matches(sub, reference);
        if (matches.isEmpty()) return null;
        MatchDate first = matches.getFirst();
        return new MatchDate(index + first.start(), index + first.end(), first.value());
    }

    private List<MatchDate> matches(String text, LocalDateTime reference) {
        List<MatchDate> out = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        Matcher matcher = DATE.matcher(text);
        while (matcher.find()) {
            if (!seen.add(matcher.start())) continue;
            LocalDateTime value = toDateTime(matcher.group(1), matcher.group(2), matcher.group(3),
                    text.substring(matcher.end()), reference);
            if (value != null) out.add(new MatchDate(matcher.start(), matcher.end(), value));
        }
        return out;
    }

    private List<LocalDateTime> allDates(String text, LocalDateTime reference) {
        return matches(text, reference).stream().map(m -> m.value).distinct().toList();
    }

    private LocalDateTime toDateTime(String year, String month, String day, String remainder, LocalDateTime reference) {
        try {
            int y = year == null ? reference.getYear() : Integer.parseInt(year);
            LocalDate date = LocalDate.of(y, Integer.parseInt(month), Integer.parseInt(day));
            Matcher time = TIME.matcher(remainder.substring(0, Math.min(remainder.length(), 12)));
            LocalTime localTime = LocalTime.MIDNIGHT;
            if (time.find()) {
                int hour = Integer.parseInt(time.group(1));
                int minute = Integer.parseInt(time.group(2));
                if (hour < 24 && minute < 60) localTime = LocalTime.of(hour, minute);
            }
            return LocalDateTime.of(date, localTime);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 带原文片段的抽取值：value 为正则捕获组，snippet 为完整匹配原文 */
    private record MatchValue(String value, String snippet) {
    }

    private MatchValue matchValue(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) return null;
        return new MatchValue(matcher.group(1).trim(),
                matcher.group().replaceAll("\\s+", " ").trim());
    }

    /** 截取日期命中前后的原文窗口作为证据片段 */
    private String snippet(String text, int start, int end) {
        int from = Math.max(0, start - 30);
        int to = Math.min(text.length(), end + 15);
        return text.substring(from, to).replaceAll("\\s+", " ").trim();
    }

    private String firstLine(String text) {
        for (String line : text.split("\n")) {
            String value = line.trim();
            if (value.length() >= 6) return value.length() > 80 ? value.substring(0, 80) : value;
        }
        String value = text.replace("\n", " ").trim();
        if (value.isEmpty()) return "未命名信息";
        return value.length() > 80 ? value.substring(0, 80) : value;
    }

    private record MatchDate(int start, int end, LocalDateTime value) {
    }

    public static String normalizeForFingerprint(String title) {
        return title == null ? "" : title.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Punct}，。；：、【】“”（）]", "");
    }
}
