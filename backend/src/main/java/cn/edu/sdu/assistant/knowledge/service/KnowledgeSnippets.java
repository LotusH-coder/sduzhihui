package cn.edu.sdu.assistant.knowledge.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** 知识库纯函数工具：关键词解析/序列化、命中片段截取、查询词清洗、文件名推断标题。 */
public final class KnowledgeSnippets {

    public static final int MAX_KEYWORDS = 10;
    private static final ObjectMapper JSON = new ObjectMapper();

    private KnowledgeSnippets() {
    }

    /** 关键词原始输入按中英文逗号/分号/空白切分，去重、去空、限量。 */
    public static List<String> parseKeywords(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String part : raw.split("[,，;；\\s]+")) {
            String value = part.trim();
            if (!value.isEmpty()) result.add(value);
            if (result.size() >= MAX_KEYWORDS) break;
        }
        return List.copyOf(result);
    }

    /** 关键词列表序列化为 JSON 数组字符串（keywords 列为 JSON 类型）。 */
    public static String keywordsJson(List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) return null;
        try {
            return JSON.writeValueAsString(keywords);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("关键词序列化失败", e);
        }
    }

    /** 数据库 keywords JSON 字符串解析为列表，解析失败时如实返回空列表。 */
    public static List<String> parseKeywordsJson(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<String> values = JSON.readValue(json, new TypeReference<List<String>>() {
            });
            return values == null ? List.of() : values.stream().filter(v -> v != null && !v.isBlank()).toList();
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    /**
     * 返回正文中首次命中查询词附近的片段（含前后文，省略号标注截断）。
     * 整句未命中时逐词尝试；全部未命中或无查询词时返回开头片段，绝不虚构正文。
     */
    public static String snippet(String content, String query, int length) {
        if (content == null || content.isBlank()) return "";
        String text = content.replaceAll("\\s+", " ").trim();
        if (length <= 0 || text.length() <= length) return text;
        if (query == null || query.isBlank()) return text.substring(0, length) + "…";
        List<String> candidates = new ArrayList<>();
        candidates.add(query.trim());
        candidates.addAll(Arrays.stream(query.trim().split("\\s+")).filter(s -> !s.isBlank()).toList());
        for (String candidate : candidates) {
            int at = text.toLowerCase(Locale.ROOT).indexOf(candidate.toLowerCase(Locale.ROOT));
            if (at < 0) continue;
            int start = Math.max(0, at - length / 4);
            int end = Math.min(text.length(), start + length);
            StringBuilder piece = new StringBuilder();
            if (start > 0) piece.append('…');
            piece.append(text, start, end);
            if (end < text.length()) piece.append('…');
            return piece.toString();
        }
        return text.substring(0, length) + "…";
    }

    /** 清洗布尔模式查询词：去掉 + - > < ( ) ~ * " 等运算符，避免语法错误。 */
    public static String sanitizeBooleanQuery(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("[+\\-><()~*\"@]", " ").replaceAll("\\s+", " ").trim();
    }

    /** 按空白/标点/中文助词拆分问题词，长词优先。无标点中文句的关键兜底。 */
    public static List<String> questionTerms(String question) {
        if (question == null || question.isBlank()) return List.of();
        String softened = sanitizeBooleanQuery(question)
                .replaceAll("由于|因此|所以|而且|但是|如果|什么|哪些|怎么|怎样", " ")
                .replaceAll("[的了是在有和与或但就也还都把被让给对为从向]", " ");
        return Arrays.stream(softened.split("[\\s，。！？；：、,.!?;:：]+"))
                .filter(s -> s.length() >= 2)
                .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                .toList();
    }

    /**
     * 面向中文模糊/错字问句的多词组扩展：在原有问句词项之外，补充连续子串词组，
     * 例如「一加一可以等于几」→「一加一可以等于几」「一加一可以等于」「加一可以等于」
     * 「一加一」「等于」「一加一可以」等，便于分别检索后合并命中。
     * 仅做字符串切分，不生成任何不存在于原问句的语义，来源仍来自真实资料。
     */
    public static List<String> expandQuestionTerms(String question) {
        LinkedHashSet<String> terms = new LinkedHashSet<>(questionTerms(question));
        String softened = sanitizeBooleanQuery(question)
                .replaceAll("由于|因此|所以|而且|但是|如果|什么|哪些|怎么|怎样|可以|是否|请问|一下", " ")
                .replaceAll("[的了是在有和与或但就也还都把被让给对为从向吗呢吧啊]", " ");
        for (String part : softened.split("[\\s，。！？；：、,.!?;:：]+")) {
            String s = part.trim();
            if (s.length() < 2) continue;
            terms.add(s);
            // 连续中文子串：长度 2..min(s.length, 6)，长词优先，供 LIKE 兜底逐词组命中
            int max = Math.min(s.length(), 6);
            for (int len = max; len >= 2; len--) {
                for (int i = 0; i + len <= s.length(); i++) {
                    terms.add(s.substring(i, i + len));
                }
            }
        }
        // 整句（清洗后）也保留，供精确匹配优先
        if (!softened.isBlank()) terms.add(softened.trim());
        return terms.stream().filter(s -> s.length() >= 2).limit(40).toList();
    }

    /** 文件名去扩展名作为默认标题。 */
    public static String titleFromFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) return "未命名资料";
        String name = fileName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
