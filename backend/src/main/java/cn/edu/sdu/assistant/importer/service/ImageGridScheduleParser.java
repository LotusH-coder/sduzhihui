package cn.edu.sdu.assistant.importer.service;

import cn.edu.sdu.assistant.importer.dto.CourseScheduleCandidate;
import cn.edu.sdu.assistant.importer.service.OcrLayout.Line;
import cn.edu.sdu.assistant.importer.service.OcrLayout.Word;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 网格课表截图 → 课程候选。
 *
 * 思路：
 *  1. 表头日期（如 11/23 … 11/29）作为 7 个列锚点，按 x 距离把 OCR 词归入所在列；
 *  2. 左侧时间（08:00 / 09:50 …）两两成对确定节数，再用表格文字的纵向空隙切出每一节的上下边界；
 *  3. 同一单元格内的词先按重叠关系还原成视觉行，再按行/按 x 拼回课程名与地点（OCR 折行处不加空格）。
 *
 * 只有在能确认 7 个等距日期列和至少 2 个时间行时才生效；否则返回空列表，
 * 由调用方回退为「整张图片一段文本」的保守候选，避免把错误的星期写进课表。
 */
public final class ImageGridScheduleParser {

    private static final Pattern DATE = Pattern.compile("^\\d{1,2}/\\d{1,2}$");
    private static final Pattern TIME = Pattern.compile("^([01]?\\d|2[0-3])[:：]([0-5]\\d)$");
    /** 合并同一文本行内相邻词的 x 间距阈值（日期被拆成 "1","1","/","2","3"）。 */
    private static final double DATE_MERGE_GAP = 30;
    private static final double TIME_MERGE_GAP = 14;
    /** 相邻节之间的时间 y 间距明显大于节内起止时间的间距。 */
    private static final double ROW_GAP = 120;
    /** 表格文字纵向间隙超过该值时视为换了一节（同一节内课程名与地点之间可空出约 60px）。 */
    private static final double ROW_MERGE_GAP = 70;

    private ImageGridScheduleParser() {}

    public static List<CourseScheduleCandidate> tryParse(OcrLayout layout, String semester) {
        if (layout == null || layout.lines() == null || layout.lines().isEmpty()) return List.of();
        List<Anchor> dates = dateAnchors(layout.lines());
        if (dates.size() != 7) return List.of();

        double spacing = (dates.get(6).centerX() - dates.get(0).centerX()) / 6;
        if (spacing < 40) return List.of();
        for (int i = 1; i < 7; i++) {
            double expected = dates.get(0).centerX() + spacing * i;
            if (Math.abs(dates.get(i).centerX() - expected) > spacing * 0.3) return List.of();
        }

        double headerY = dates.stream().mapToDouble(Anchor::centerY).average().orElse(0);
        double leftBound = dates.get(0).centerX() - spacing / 2;
        double rightBound = dates.get(6).centerX() + spacing / 2;
        List<Word> tableWords = tableWords(layout.lines(), headerY, leftBound, rightBound);
        List<Row> rows = detectRows(layout.lines(), tableWords, headerY, leftBound);
        if (rows.size() < 2) return List.of();

        Map<String, List<Word>> cells = new LinkedHashMap<>();
        for (Word word : tableWords) {
            double y = word.centerY();
            if (y < rows.get(0).top() || y > rows.get(rows.size() - 1).bottom()) continue;
            int row = rowIndex(rows, y);
            if (row < 0) continue;
            int col = nearestColumn(dates, word.centerX());
            cells.computeIfAbsent(row + ":" + col, key -> new ArrayList<>()).add(word);
        }

        List<CourseScheduleCandidate> result = new ArrayList<>();
        for (Map.Entry<String, List<Word>> entry : cells.entrySet()) {
            String[] position = entry.getKey().split(":");
            int row = Integer.parseInt(position[0]);
            int col = Integer.parseInt(position[1]);
            String cellText = joinCell(entry.getValue());
            if (cellText.isBlank()) continue;

            int at = cellText.indexOf('@');
            String name = trimNoise(at >= 0 ? cellText.substring(0, at) : cellText);
            String location = trimNoise(at >= 0 ? cellText.substring(at + 1) : "");
            if (!looksLikeCourseName(name)) continue;

            Row r = rows.get(row);
            result.add(new CourseScheduleCandidate(semester, col + 1, r.startTime(), r.endTime(),
                    location, name, "", "", WeekTypeParser.parse(""), "", "COURSE", cellText));
        }
        result.sort(Comparator.comparingInt(CourseScheduleCandidate::weekday)
                .thenComparing(c -> c.startTime() == null ? "" : c.startTime()));
        return result;
    }

    /** 表格区域内的有效词：排除表头日期、左侧时间和状态栏。 */
    private static List<Word> tableWords(List<Line> lines, double headerY, double leftBound, double rightBound) {
        List<Word> out = new ArrayList<>();
        for (Line line : lines) {
            if (line.words() == null) continue;
            for (Word word : line.words()) {
                String raw = normalize(word.text());
                if (raw.isEmpty() || DATE.matcher(raw).matches()) continue;
                if (TIME.matcher(normalizeTime(raw)).matches()) continue;
                if (word.centerY() <= headerY) continue;
                double x = word.centerX();
                if (x < leftBound || x > rightBound) continue;
                out.add(word);
            }
        }
        return out;
    }

    /** 表头日期锚点：把同一行的碎词拼成 "11/23" 这类 token。 */
    private static List<Anchor> dateAnchors(List<Line> lines) {
        List<Anchor> found = new ArrayList<>();
        for (Line line : lines) {
            for (Token token : mergeTokens(line, DATE_MERGE_GAP)) {
                if (DATE.matcher(token.text()).matches()) {
                    found.add(new Anchor(token.text(), token.centerX(), token.centerY()));
                }
            }
        }
        found.sort(Comparator.comparingDouble(Anchor::centerX));
        List<Anchor> unique = new ArrayList<>();
        for (Anchor anchor : found) {
            boolean duplicated = unique.stream().anyMatch(existing ->
                    Math.abs(existing.centerX() - anchor.centerX()) < 15
                            && Math.abs(existing.centerY() - anchor.centerY()) < 15);
            if (!duplicated) unique.add(anchor);
        }
        return unique;
    }

    /**
     * 左侧时间两两成对得到节数和起止时间；
     * 表格文字的纵向空隙用于切分每一节的实际边界，避免时间标签居中导致边界落进下一节的文字里。
     */
    private static List<Row> detectRows(List<Line> lines, List<Word> tableWords, double headerY, double leftBound) {
        List<Anchor> times = new ArrayList<>();
        for (Line line : lines) {
            for (Token token : mergeTokens(line, TIME_MERGE_GAP)) {
                if (token.centerX() >= leftBound || token.centerY() <= headerY) continue;
                String time = normalizeTime(token.text());
                if (TIME.matcher(time).matches()) times.add(new Anchor(time, token.centerX(), token.centerY()));
            }
        }
        if (times.size() < 2) return List.of();
        times.sort(Comparator.comparingDouble(Anchor::centerY));

        List<List<Anchor>> groups = new ArrayList<>();
        for (Anchor time : times) {
            boolean newRow = groups.isEmpty();
            if (!newRow) {
                List<Anchor> last = groups.get(groups.size() - 1);
                newRow = time.centerY() - last.get(last.size() - 1).centerY() > ROW_GAP;
            }
            if (newRow) groups.add(new ArrayList<>());
            groups.get(groups.size() - 1).add(time);
        }

        List<String[]> timePairs = new ArrayList<>();
        List<Double> centers = new ArrayList<>();
        for (List<Anchor> group : groups) {
            centers.add(group.stream().mapToDouble(Anchor::centerY).average().orElse(0));
            // 一节通常有一对起止时间；只识别到一个时间时留空，由用户确认时补齐
            timePairs.add(group.size() >= 2
                    ? new String[]{toTime(group.get(0).text()), toTime(group.get(group.size() - 1).text())}
                    : new String[]{"", ""});
        }

        double firstGap = centers.size() > 1 ? centers.get(1) - centers.get(0) : 320;
        double lastGap = centers.size() > 1 ? centers.get(centers.size() - 1) - centers.get(centers.size() - 2) : 320;
        List<double[]> bands = textBands(tableWords.stream()
                .filter(word -> word.centerY() >= centers.get(0) - firstGap * 0.62)
                .filter(word -> word.centerY() <= times.get(times.size() - 1).centerY() + firstGap * 0.5)
                .toList());
        List<Row> rows = new ArrayList<>();
        if (bands.size() == groups.size()) {
            for (int i = 0; i < bands.size(); i++) {
                rows.add(new Row(bands.get(i)[0] - 2, bands.get(i)[1] + 2,
                        timePairs.get(i)[0], timePairs.get(i)[1]));
            }
            return rows;
        }

        // 文字块与节数对不上（例如跨节合并单元格）时，退回按时间中心等分
        for (int i = 0; i < centers.size(); i++) {
            double top = i == 0 ? centers.get(0) - firstGap * 0.6 : (centers.get(i - 1) + centers.get(i)) / 2;
            double bottom = i == centers.size() - 1
                    ? centers.get(i) + lastGap * 0.6
                    : (centers.get(i) + centers.get(i + 1)) / 2;
            rows.add(new Row(top, bottom, timePairs.get(i)[0], timePairs.get(i)[1]));
        }
        return rows;
    }

    /** 按纵向空隙把表格文字切成若干节，返回每节的 [top, bottom]。 */
    private static List<double[]> textBands(List<Word> words) {
        List<Word> sorted = new ArrayList<>(words);
        sorted.sort(Comparator.comparingDouble(Word::y));
        List<double[]> bands = new ArrayList<>();
        for (Word word : sorted) {
            double top = word.y();
            double bottom = word.y() + word.h();
            if (bands.isEmpty() || top - bands.get(bands.size() - 1)[1] > ROW_MERGE_GAP) {
                bands.add(new double[]{top, bottom});
            } else {
                bands.get(bands.size() - 1)[1] = Math.max(bands.get(bands.size() - 1)[1], bottom);
            }
        }
        return bands;
    }

    /** 把一行里的词按 x 合并成 token；日期和时间的碎词由此还原。 */
    private static List<Token> mergeTokens(Line line, double maxGap) {
        if (line == null || line.words() == null || line.words().isEmpty()) return List.of();
        List<Word> words = new ArrayList<>(line.words());
        words.sort(Comparator.comparingDouble(Word::x));

        List<Token> tokens = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        double left = 0;
        double right = 0;
        double ySum = 0;
        int count = 0;
        for (Word word : words) {
            String normalized = normalize(word.text());
            if (normalized.isEmpty()) continue;
            if (text.length() == 0) {
                left = word.x();
                right = word.x() + word.w();
                ySum = word.centerY();
                count = 1;
                text.append(normalized);
            } else if (word.x() - right <= maxGap) {
                right = Math.max(right, word.x() + word.w());
                ySum += word.centerY();
                count++;
                text.append(normalized);
            } else {
                tokens.add(new Token(text.toString(), left, right, ySum / count));
                left = word.x();
                right = word.x() + word.w();
                ySum = word.centerY();
                count = 1;
                text.setLength(0);
                text.append(normalized);
            }
        }
        if (text.length() > 0) tokens.add(new Token(text.toString(), left, right, ySum / count));
        return tokens;
    }

    /**
     * 单元格内先按纵向重叠还原视觉行，再逐行按 x 拼接。
     * 直接按中心点排序会在字号不同（汉字与数字）时打乱同一行的顺序。
     */
    private static String joinCell(List<Word> words) {
        List<Word> sorted = new ArrayList<>(words);
        sorted.sort(Comparator.comparingDouble(Word::y).thenComparingDouble(Word::x));
        List<List<Word>> lines = new ArrayList<>();
        double lineTop = 0;
        double lineBottom = 0;
        for (Word word : sorted) {
            double overlap = Math.min(lineBottom, word.y() + word.h()) - Math.max(lineTop, word.y());
            double minHeight = Math.min(word.h(), lineBottom - lineTop);
            if (lines.isEmpty() || overlap < minHeight * 0.5) {
                lines.add(new ArrayList<>());
                lineTop = word.y();
                lineBottom = word.y() + word.h();
            } else {
                lineBottom = Math.max(lineBottom, word.y() + word.h());
            }
            lines.get(lines.size() - 1).add(word);
        }

        StringBuilder text = new StringBuilder();
        for (List<Word> line : lines) {
            line.sort(Comparator.comparingDouble(Word::x));
            for (Word word : line) text.append(normalize(word.text()));
        }
        // OCR 常把数字之间的 "-" 识别成「一」，这里还原
        return text.toString().replaceAll("(?<=\\d)[一—–](?=\\d)", "-");
    }

    private static int nearestColumn(List<Anchor> dates, double x) {
        int best = 0;
        double min = Double.MAX_VALUE;
        for (int i = 0; i < dates.size(); i++) {
            double distance = Math.abs(dates.get(i).centerX() - x);
            if (distance < min) {
                min = distance;
                best = i;
            }
        }
        return best;
    }

    private static int rowIndex(List<Row> rows, double y) {
        for (int i = 0; i < rows.size(); i++) {
            if (y >= rows.get(i).top() && y <= rows.get(i).bottom()) return i;
        }
        return -1;
    }

    private static boolean looksLikeCourseName(String name) {
        if (name == null || name.length() < 2 || name.length() > 60) return false;
        boolean hasHan = name.chars().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN);
        if (!hasHan) return false;
        return !name.matches(".*\\d{1,2}/\\d{1,2}.*") && !name.matches("^第?\\d+\\s*周.*");
    }

    private static String normalize(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "").trim();
    }

    /** 纠正时间里的常见 OCR 误识："]2:00" → "12:00"，"16:]0" → "16:10"。 */
    private static String normalizeTime(String value) {
        return normalize(value)
                .replace(']', '1').replace('|', '1')
                .replace('I', '1').replace('l', '1');
    }

    private static String toTime(String normalized) {
        Matcher matcher = TIME.matcher(normalized);
        if (!matcher.matches()) return "";
        return String.format("%02d:%s", Integer.parseInt(matcher.group(1)), matcher.group(2));
    }

    private static String trimNoise(String value) {
        if (value == null) return "";
        return value.replaceAll("^[\\s:：,，。.;；]+|[\\s:：,，。.;；]+$", "");
    }

    private record Anchor(String text, double centerX, double centerY) {}

    private record Token(String text, double left, double right, double centerY) {
        double centerX() { return (left + right) / 2; }
    }

    private record Row(double top, double bottom, String startTime, String endTime) {}
}
