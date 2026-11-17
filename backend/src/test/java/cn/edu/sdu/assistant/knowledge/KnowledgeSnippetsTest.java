package cn.edu.sdu.assistant.knowledge;

import cn.edu.sdu.assistant.knowledge.service.KnowledgeSnippets;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KnowledgeSnippetsTest {

    @Test
    void parseKeywordsSplitsBothCommasAndDeduplicates() {
        List<String> result = KnowledgeSnippets.parseKeywords(" 软件工程，实验二;OOAD,  需求分析 ，软件工程 ");
        assertEquals(List.of("软件工程", "实验二", "OOAD", "需求分析"), result);
    }

    @Test
    void parseKeywordsLimitsToTen() {
        List<String> result = KnowledgeSnippets.parseKeywords("a,b,c,d,e,f,g,h,i,j,k,l");
        assertEquals(10, result.size());
        assertEquals(List.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j"), result);
    }

    @Test
    void parseKeywordsBlankReturnsEmpty() {
        assertTrue(KnowledgeSnippets.parseKeywords(null).isEmpty());
        assertTrue(KnowledgeSnippets.parseKeywords("  ，； ").isEmpty());
    }

    @Test
    void keywordsJsonRoundTrip() {
        String json = KnowledgeSnippets.keywordsJson(List.of("软件工程", "实验二"));
        assertEquals(List.of("软件工程", "实验二"), KnowledgeSnippets.parseKeywordsJson(json));
        assertNull(KnowledgeSnippets.keywordsJson(List.of()));
        assertTrue(KnowledgeSnippets.parseKeywordsJson("not-json").isEmpty());
    }

    @Test
    void snippetHitsQueryMiddleWithEllipsis() {
        String prefix = "前".repeat(300);
        String suffix = "后".repeat(300);
        String content = prefix + "依赖注入是 Spring 的核心机制" + suffix;
        String snippet = KnowledgeSnippets.snippet(content, "依赖注入", 100);
        assertTrue(snippet.startsWith("…"));
        assertTrue(snippet.endsWith("…"));
        assertTrue(snippet.contains("依赖注入"));
        assertTrue(snippet.length() <= 102);
    }

    @Test
    void snippetFallsBackToTokenWhenWholeQueryMisses() {
        String content = "课程目标是掌握面向对象分析与设计方法。".repeat(10);
        String snippet = KnowledgeSnippets.snippet(content, "面向对象 设计方法", 50);
        assertTrue(snippet.contains("面向对象") || snippet.contains("设计方法"));
    }

    @Test
    void snippetNoHitReturnsHead() {
        String content = "这是一段完全无关的正文内容。".repeat(20);
        String snippet = KnowledgeSnippets.snippet(content, "量子力学", 20);
        assertTrue(snippet.startsWith("这是一段"));
        assertTrue(snippet.endsWith("…"));
    }

    @Test
    void snippetShortContentReturnsAsIs() {
        assertEquals("短内容", KnowledgeSnippets.snippet("短内容", "任意", 100));
        assertEquals("", KnowledgeSnippets.snippet(null, "任意", 100));
    }

    @Test
    void sanitizeBooleanQueryStripsOperators() {
        assertEquals("spring boot", KnowledgeSnippets.sanitizeBooleanQuery("+spring -boot *"));
        assertEquals("软件工程", KnowledgeSnippets.sanitizeBooleanQuery("\"软件工程\""));
        assertEquals("", KnowledgeSnippets.sanitizeBooleanQuery("  +  "));
    }

    @Test
    void questionTermsSortsByLengthDescending() {
        List<String> terms = KnowledgeSnippets.questionTerms("ab 中间词 cde +f*");
        assertEquals(List.of("中间词", "cde", "ab"), terms);
    }

    @Test
    void titleFromFileNameStripsExtension() {
        assertEquals("软件工程实验二", KnowledgeSnippets.titleFromFileName("软件工程实验二.pdf"));
        assertEquals("notes", KnowledgeSnippets.titleFromFileName("a/b/c/notes.md"));
        assertEquals("无扩展名", KnowledgeSnippets.titleFromFileName("无扩展名"));
        assertEquals("未命名资料", KnowledgeSnippets.titleFromFileName(" "));
    }
}
