package jupas.core;

import jupas.data.Programme;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 实时抓取 JUPAS 官方网站（www.jupas.edu.hk）单门课程公开资讯（简介、学费、项目网站网址等），带 6 小时内存缓存。
 */
@Service
public class JupasOfficialInfoService {

    private static final long CACHE_TTL_MS = 6L * 60 * 60 * 1000;

    private static final Map<String, String> INST_TO_SLUG = Map.ofEntries(
            Map.entry("CITYU", "cityu"),
            Map.entry("HKBU", "hkbu"),
            Map.entry("LU", "ln"),
            Map.entry("LN", "ln"),
            Map.entry("CUHK", "cuhk"),
            Map.entry("EDUHK", "eduhk"),
            Map.entry("POLYU", "polyu"),
            Map.entry("HKUST", "hkust"),
            Map.entry("HKU", "hku"),
            Map.entry("HKMU", "hkmu"),
            Map.entry("SSSDP", "sssdp")
    );

    private static final Pattern TITLE_PAT = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern META_DESC_PAT = Pattern.compile("<meta[^>]+(?:name|property)=[\"'](?:description|og:description)[\"'][^>]+content=[\"'](.*?)[\"']", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern META_DESC_REV_PAT = Pattern.compile("<meta[^>]+content=[\"'](.*?)[\"'][^>]+(?:name|property)=[\"'](?:description|og:description)[\"']", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TR_PAT = Pattern.compile("<tr[^>]*>(.*?)</tr>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern CELL_PAT = Pattern.compile("<t[hd][^>]*>(.*?)</t[hd]>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DL_PAIR_PAT = Pattern.compile("<dt[^>]*>(.*?)</dt>\\s*<dd[^>]*>(.*?)</dd>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern HREF_PAT = Pattern.compile("href=[\"'](https?://[^\"'\\s<>]+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCRIPT_STYLE_PAT = Pattern.compile("<(script|style|noscript|nav|header|footer)[^>]*>.*?</\\1>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TAG_PAT = Pattern.compile("<[^>]+>");
    private static final Pattern P_PAT = Pattern.compile("<p[^>]*>(.*?)</p>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DESC_BLOCK_PAT = Pattern.compile(
            "(?:課程簡介|課程介紹|課程特色|Programme\\s+Description|Programme\\s+Overview|Programme\\s+Aims|課程目標)[^<]{0,20}</(?:h\\d|th|dt|div|span|strong|p)>\\s*(?:<[^>]+>\\s*)*([^<]{20,700})",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    private static final Pattern TUITION_INLINE_PAT = Pattern.compile(
            "(?:HK\\$\\s?[\\d,]+(?:\\s*(?:per\\s+annum|p\\.a\\.|/\\s*year|每年|／年|per\\s+year))?)",
            Pattern.CASE_INSENSITIVE
    );

    private record CacheEntry(Map<String, Object> payload, long expiresAt) {}

    private final JupasDataCacheService cacheService;
    private final HttpClient httpClient;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public JupasOfficialInfoService(JupasDataCacheService cacheService) {
        this.cacheService = cacheService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public Map<String, Object> fetchOfficialInfo(String jupasCode, String langParam) {
        String code = jupasCode == null ? "" : jupasCode.trim().toUpperCase(Locale.ROOT);
        String jupasLang = "en".equalsIgnoreCase(langParam) ? "en" : "tc";
        String cacheKey = code + "|" + jupasLang;

        CacheEntry hit = cache.get(cacheKey);
        long now = System.currentTimeMillis();
        if (hit != null && hit.expiresAt() > now) {
            return hit.payload();
        }

        Programme prog = cacheService.getProgramme(code).orElse(null);
        String inst = prog != null && prog.getInstitution() != null ? prog.getInstitution() : "";
        String slug = resolveSlug(inst, code);
        String officialUrl = slug.isEmpty()
                ? "https://www.jupas.edu.hk/" + jupasLang + "/programmes-offered/"
                : "https://www.jupas.edu.hk/" + jupasLang + "/programme/" + slug + "/" + code + "/";

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jupasCode", code);
        result.put("institution", inst);
        result.put("officialUrl", officialUrl);
        String dbRemark = "en".equals(jupasLang)
                ? (prog != null && prog.getRemarkEn() != null ? prog.getRemarkEn() : (prog != null ? prog.getRemarkZh() : ""))
                : (prog != null && prog.getRemarkZh() != null ? prog.getRemarkZh() : (prog != null ? prog.getRemarkEn() : ""));
        result.put("remarkZh", prog != null ? prog.getRemarkZh() : null);
        result.put("remarkEn", prog != null ? prog.getRemarkEn() : null);
        result.put("dbRemark", dbRemark == null ? "" : dbRemark.trim());
        result.put("fetchedLive", false);

        List<Map<String, String>> fields = new ArrayList<>();
        String summary = "";
        String tuitionFee = "";
        String programmeWebsite = "";

        if (!slug.isEmpty()) {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(officialUrl))
                        .timeout(Duration.ofSeconds(10))
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        .header("Accept-Language", "en".equals(jupasLang) ? "en-US,en;q=0.9" : "zh-HK,zh;q=0.9,en;q=0.8")
                        .GET()
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                result.put("httpStatus", resp.statusCode());
                if (resp.statusCode() >= 200 && resp.statusCode() < 300 && resp.body() != null) {
                    String html = resp.body();
                    result.put("fetchedLive", true);

                    Matcher tm = TITLE_PAT.matcher(html);
                    if (tm.find()) {
                        result.put("pageTitle", cleanText(tm.group(1)));
                    }

                    String bodyNoScripts = SCRIPT_STYLE_PAT.matcher(html).replaceAll(" ");
                    Set<String> seenLabels = new HashSet<>();

                    // 1a. 提取 <tr> 表格字段
                    Matcher trm = TR_PAT.matcher(bodyNoScripts);
                    while (trm.find()) {
                        String rowHtml = trm.group(1);
                        Matcher cm = CELL_PAT.matcher(rowHtml);
                        List<String> rawCells = new ArrayList<>();
                        List<String> textCells = new ArrayList<>();
                        while (cm.find()) {
                            String rawCell = cm.group(1);
                            String txt = cleanText(rawCell);
                            if (!txt.isEmpty()) {
                                rawCells.add(rawCell);
                                textCells.add(txt);
                            }
                        }
                        if (textCells.size() >= 2) {
                            String label = textCells.get(0);
                            String val = textCells.get(1);
                            String rawVal = rawCells.get(1);
                            String lowerLabel = label.toLowerCase(Locale.ROOT);
                            if (tuitionFee.isEmpty() && isTuitionLabel(lowerLabel, label)) {
                                tuitionFee = val;
                            }
                            if (programmeWebsite.isEmpty() && isWebsiteLabel(lowerLabel, label)) {
                                String href = extractExternalHref(rawVal);
                                programmeWebsite = !href.isEmpty() ? href : (val.startsWith("http") ? val : "");
                            }
                            if (summary.isEmpty() && isSummaryLabel(lowerLabel, label)) {
                                summary = val;
                            }
                            if (fields.size() < 6 && label.length() <= 36 && val.length() <= 220 && isExtraField(label) && seenLabels.add(label)) {
                                fields.add(Map.of("label", label, "value", val));
                            }
                        }
                    }

                    // 1b. 提取 <dl><dt>/<dd> 结构（部分 JUPAS 页面使用定义列表）
                    Matcher dlm = DL_PAIR_PAT.matcher(bodyNoScripts);
                    while (dlm.find()) {
                        String label = cleanText(dlm.group(1));
                        String rawVal = dlm.group(2);
                        String val = cleanText(rawVal);
                        if (label.isEmpty() || val.isEmpty()) continue;
                        String lowerLabel = label.toLowerCase(Locale.ROOT);
                        if (tuitionFee.isEmpty() && isTuitionLabel(lowerLabel, label)) {
                            tuitionFee = val;
                        }
                        if (programmeWebsite.isEmpty() && isWebsiteLabel(lowerLabel, label)) {
                            String href = extractExternalHref(rawVal);
                            programmeWebsite = !href.isEmpty() ? href : (val.startsWith("http") ? val : "");
                        }
                        if (summary.isEmpty() && isSummaryLabel(lowerLabel, label)) {
                            summary = val;
                        }
                        if (fields.size() < 6 && label.length() <= 36 && val.length() <= 220 && isExtraField(label) && seenLabels.add(label)) {
                            fields.add(Map.of("label", label, "value", val));
                        }
                    }

                    // 2. 补充提取简介（标题后段落 / meta description / 正文首段）
                    if (summary.isEmpty()) {
                        Matcher dbm = DESC_BLOCK_PAT.matcher(bodyNoScripts);
                        if (dbm.find()) {
                            String candidate = cleanText(dbm.group(1));
                            if (candidate.length() >= 20) summary = candidate;
                        }
                    }
                    if (summary.isEmpty()) {
                        Matcher dm = META_DESC_PAT.matcher(html);
                        if (dm.find()) {
                            summary = cleanText(dm.group(1));
                        } else {
                            Matcher dmr = META_DESC_REV_PAT.matcher(html);
                            if (dmr.find()) summary = cleanText(dmr.group(1));
                        }
                    }
                    if (summary.isEmpty()) {
                        Matcher pm = P_PAT.matcher(bodyNoScripts);
                        while (pm.find()) {
                            String ptxt = cleanText(pm.group(1));
                            if (ptxt.length() >= 35 && !ptxt.toLowerCase(Locale.ROOT).contains("cookie") && !ptxt.contains("版權")) {
                                summary = ptxt.length() > 320 ? ptxt.substring(0, 320) + "…" : ptxt;
                                break;
                            }
                        }
                    }

                    // 3. 补充提取项目网站网址
                    if (programmeWebsite.isEmpty()) {
                        programmeWebsite = extractExternalHref(bodyNoScripts);
                    }

                    // 4. 补充提取学费
                    if (tuitionFee.isEmpty()) {
                        String plain = cleanText(bodyNoScripts);
                        Matcher fm = TUITION_INLINE_PAT.matcher(plain);
                        if (fm.find()) {
                            tuitionFee = fm.group(0).trim();
                        }
                    }
                }
            } catch (Exception ex) {
                result.put("fetchError", ex.getClass().getSimpleName());
            }
        }

        result.put("summary", summary);
        result.put("tuitionFee", tuitionFee);
        result.put("programmeWebsite", programmeWebsite);
        result.put("fields", fields);
        result.put("highlights", fields);

        Map<String, Object> immutable = Collections.unmodifiableMap(result);
        // 仅在抓取成功时缓存 6 小时；失败不长期缓存，便于重试
        if (Boolean.TRUE.equals(result.get("fetchedLive"))) {
            cache.put(cacheKey, new CacheEntry(immutable, now + CACHE_TTL_MS));
        }
        return immutable;
    }

    private String resolveSlug(String inst, String code) {
        if (inst != null && !inst.isBlank()) {
            String key = inst.trim().toUpperCase(Locale.ROOT);
            if (INST_TO_SLUG.containsKey(key)) return INST_TO_SLUG.get(key);
        }
        if (code != null) {
            if (code.startsWith("JS1")) return "cityu";
            if (code.startsWith("JS2")) return "hkbu";
            if (code.startsWith("JS7")) return "ln";
            if (code.startsWith("JS4")) return "cuhk";
            if (code.startsWith("JS8")) return "eduhk";
            if (code.startsWith("JS3")) return "polyu";
            if (code.startsWith("JS5")) return "hkust";
            if (code.startsWith("JS6")) return "hku";
            if (code.startsWith("JS9")) return "hkmu";
            if (code.startsWith("JSS")) return "sssdp";
        }
        return "";
    }

    private boolean isTuitionLabel(String lowerLabel, String label) {
        return lowerLabel.contains("tuition") || lowerLabel.contains("fee") || label.contains("學費") || label.contains("学费");
    }

    private boolean isWebsiteLabel(String lowerLabel, String label) {
        return lowerLabel.contains("website") || label.contains("網址") || label.contains("网址") || label.contains("網頁");
    }

    private boolean isSummaryLabel(String lowerLabel, String label) {
        return lowerLabel.contains("description") || lowerLabel.contains("overview")
                || label.contains("簡介") || label.contains("简介") || label.contains("目標");
    }

    private String extractExternalHref(String htmlChunk) {
        if (htmlChunk == null || htmlChunk.isEmpty()) return "";
        Matcher hm = HREF_PAT.matcher(htmlChunk);
        while (hm.find()) {
            String url = hm.group(1).trim();
            String lower = url.toLowerCase(Locale.ROOT);
            if (!lower.contains("jupas.edu.hk")
                    && !lower.contains("facebook.com")
                    && !lower.contains("instagram.com")
                    && !lower.contains("youtube.com")
                    && !lower.contains("w3.org")
                    && !lower.contains("google.com")
                    && (lower.contains(".edu.hk") || lower.contains("hku.hk") || lower.contains("cuhk") || lower.contains("ust.hk") || lower.contains("polyu") || lower.contains("cityu") || lower.contains("hkbu") || lower.contains("ln.edu") || lower.contains("eduhk") || lower.contains("hkmu") || lower.contains("programme") || lower.contains("admission"))) {
                return url;
            }
        }
        return "";
    }

    private boolean isExtraField(String label) {
        String l = label.toLowerCase(Locale.ROOT);
        if (isTuitionLabel(l, label) || isWebsiteLabel(l, label)) return false;
        return l.contains("intake") || l.contains("quota") || label.contains("學額") || label.contains("名額")
                || l.contains("duration") || label.contains("年期") || label.contains("修讀")
                || l.contains("interview") || label.contains("面試")
                || l.contains("funding") || label.contains("資助")
                || l.contains("degree") || label.contains("學位") || label.contains("資歷");
    }

    private String cleanText(String raw) {
        if (raw == null) return "";
        String s = TAG_PAT.matcher(raw).replaceAll(" ");
        s = s.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'");
        return s.replaceAll("\\s+", " ").trim();
    }
}
