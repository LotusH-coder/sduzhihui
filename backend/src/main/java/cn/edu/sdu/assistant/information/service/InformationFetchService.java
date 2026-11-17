package cn.edu.sdu.assistant.information.service;

import cn.edu.sdu.assistant.common.exception.BusinessException;
import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.information.entity.InformationSource;
import cn.edu.sdu.assistant.information.mapper.InformationSourceMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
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
 * 公开网页来源抓取。只读取用户配置的公开列表页，失败时记录到来源上，不抛出到调用方。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InformationFetchService {
    private static final Pattern PUBLISHED = Pattern.compile("发布日期\\s*[:：]\\s*(20\\d{2})[-./年](\\d{1,2})[-./月](\\d{1,2})");

    private final InformationSourceMapper sources;
    private final InformationService informationService;

    @Value("${app.information.max-items-per-source:8}") private int maxItems;
    @Value("${app.information.user-agent:Mozilla/5.0 (Windows NT 10.0; Win64; x64) SduAssistant/0.1}") private String userAgent;

    /** 手动抓取：距上次抓取不足 5 分钟时拒绝，避免频繁请求公开网页 */
    public Map<String, Object> fetch(Long sourceId) {
        InformationSource source = sources.selectById(sourceId);
        if (source == null || !UserContext.requireUserId().equals(source.getUserId())) {
            throw new BusinessException("信息来源不存在");
        }
        if (source.getLastFetchedAt() != null
                && source.getLastFetchedAt().isAfter(LocalDateTime.now().minusMinutes(5))) {
            throw new BusinessException("刚刚抓取过该来源，请 5 分钟后再试");
        }
        return fetch(source);
    }

    public Map<String, Object> fetch(InformationSource source) {
        LocalDateTime startedAt = LocalDateTime.now();
        int created = 0;
        String status = "SUCCESS";
        String error = null;
        try {
            List<Link> links = listLinks(source);
            for (Link link : links) {
                try {
                    if (ingestLink(source, link) != null) created++;
                } catch (Exception e) {
                    log.warn("抓取详情失败 {}：{}", link.url, e.getMessage());
                }
            }
        } catch (Exception e) {
            status = "FAILED";
            error = truncate(e.getMessage(), 500);
            if (error == null || error.isBlank()) error = "抓取失败";
            log.warn("抓取来源失败 {}：{}", source.getSourceUrl(), e.getMessage());
        }
        // 成功后按来源配置的间隔排期；失败按指数退避重试（30/60/120…分钟，上限 24 小时）
        int failures = "FAILED".equals(status)
                ? (source.getConsecutiveFailures() == null ? 0 : source.getConsecutiveFailures()) + 1 : 0;
        int intervalMinutes = source.getFetchIntervalMinutes() == null || source.getFetchIntervalMinutes() <= 0
                ? 360 : source.getFetchIntervalMinutes();
        long nextDelayMinutes = failures == 0
                ? intervalMinutes : Math.min(30L << (failures - 1), 1440);
        sources.update(null, Wrappers.<InformationSource>lambdaUpdate()
                .eq(InformationSource::getId, source.getId())
                .set(InformationSource::getLastFetchedAt, startedAt)
                .set(InformationSource::getLastStatus, status)
                .set(InformationSource::getLastError, error)
                .set(InformationSource::getConsecutiveFailures, failures)
                .set(InformationSource::getNextFetchAt, startedAt.plusMinutes(nextDelayMinutes)));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sourceId", source.getId());
        result.put("status", status);
        result.put("newCount", created);
        result.put("fetchedAt", startedAt);
        result.put("nextFetchAt", startedAt.plusMinutes(nextDelayMinutes));
        result.put("message", error == null
                ? (created == 0 ? "未发现新内容" : "新增 " + created + " 条信息")
                : (failures < 3 ? error + "；稍后将自动重试" : error + "；已连续失败 " + failures + " 次，将延长重试间隔"));
        return result;
    }

    private Object ingestLink(InformationSource source, Link link) throws Exception {
        String html = download(link.url, source.getEncoding());
        Document document = Jsoup.parse(html, link.url);
        document.select("script,style,nav,header,footer").remove();
        String title = cleanTitle(document.title(), link.text);
        Element content = document.selectFirst(".v_news_content, #vsb_content, .article-content, .news-content, article");
        String text = content == null ? document.body().text() : content.text();
        if (text == null || text.isBlank()) return null;
        LocalDateTime publishedAt = publishedAt(document.text());
        return informationService.ingest(source.getUserId(), source.getId(), source.getName(), title, text,
                link.url, publishedAt, null, null, true, false);
    }

    private List<Link> listLinks(InformationSource source) throws Exception {
        String html = download(source.getSourceUrl(), source.getEncoding());
        Document document = Jsoup.parse(html, source.getSourceUrl());
        List<Element> anchors = new ArrayList<>(document.select(
                "li a[href], .news-list a[href], .notice-list a[href], .list a[href], table a[href]"));
        if (anchors.isEmpty()) anchors = new ArrayList<>(document.select("a[href]"));
        Set<String> seen = new LinkedHashSet<>();
        List<Link> links = new ArrayList<>();
        for (Element anchor : anchors) {
            String url = anchor.absUrl("href");
            String text = anchor.text().trim();
            if (url.isBlank() || !url.startsWith("http")) continue;
            if (url.equals(source.getSourceUrl()) || url.contains("javascript:")) continue;
            if (url.contains("wbtreeid") || url.contains("list.jsp")) continue;
            if (text.length() < 8 || text.length() > 200) continue;
            if (!url.matches(".*\\d{2,}.*")) continue;
            if (!seen.add(url)) continue;
            links.add(new Link(url, text));
            if (links.size() >= Math.max(1, maxItems)) break;
        }
        return links;
    }

    private String download(String url, String encoding) throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", userAgent)
                .GET().build();
        HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() / 100 != 2) throw new IllegalStateException("网页返回 " + response.statusCode());
        Charset charset = charset(response.headers().firstValue("Content-Type").orElse(""), response.body(), encoding);
        return new String(response.body(), charset);
    }

    private Charset charset(String contentType, byte[] bytes, String configured) {
        Matcher matcher = Pattern.compile("charset=([\\w-]+)", Pattern.CASE_INSENSITIVE).matcher(contentType);
        String name = matcher.find() ? matcher.group(1) : null;
        if (name == null) {
            String head = new String(bytes, StandardCharsets.ISO_8859_1);
            Matcher meta = Pattern.compile("(?i)charset\\s*=\\s*[\"']?([\\w-]+)").matcher(head.substring(0, Math.min(head.length(), 2048)));
            if (meta.find()) name = meta.group(1);
        }
        if (name == null || name.isBlank()) name = (configured == null || configured.isBlank() ? "UTF-8" : configured);
        String normalized = name.toLowerCase(Locale.ROOT);
        if (normalized.equals("gb2312") || normalized.equals("gbk")) name = "GB18030";
        try {
            return Charset.forName(name);
        } catch (Exception e) {
            return StandardCharsets.UTF_8;
        }
    }

    private String cleanTitle(String documentTitle, String anchorText) {
        String title = documentTitle == null ? "" : Jsoup.parse(documentTitle).text().trim();
        int cut = title.indexOf("-山东大学");
        if (cut > 6) title = title.substring(0, cut).trim();
        if (title.isBlank() || title.length() < 6) title = anchorText;
        return title.length() > 240 ? title.substring(0, 240) : title;
    }

    private LocalDateTime publishedAt(String text) {
        Matcher matcher = PUBLISHED.matcher(text);
        if (!matcher.find()) return LocalDateTime.now();
        try {
            return LocalDateTime.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                    Integer.parseInt(matcher.group(3)), 0, 0);
        } catch (Exception e) {
            return LocalDateTime.now();
        }
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record Link(String url, String text) {
    }
}
