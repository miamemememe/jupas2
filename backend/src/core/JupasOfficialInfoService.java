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
 * 实时抓取 JUPAS 官方网站（www.jupas.edu.hk）单门课程公开资讯（完整多段课程简介、学费、项目网站网址等），带 6 小时内存缓存。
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
    private static final Pattern TR_PAT = Pattern.compile("<tr[^>]*>(.*?)</tr>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern CELL_PAT = Pattern.compile("<t[hd][^>]*>(.*?)</t[hd]>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DL_PAIR_PAT = Pattern.compile("<dt[^>]*>(.*?)</dt>\\s*<dd[^>]*>(.*?)</dd>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern HREF_PAT = Pattern.compile("href=[\"'](https?://[^\"'\\s<>]+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCRIPT_STYLE_PAT = Pattern.compile("<(script|style|noscript|nav|header|footer)[^>]*>.*?</\\1>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern BLOCK_BREAK_PAT = Pattern.compile("</?(?:p|div|br|li|tr|h[1-6]|section|article)[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG_PAT = Pattern.compile("<[^>]+>");
    private static final Pattern P_PAT = Pattern.compile("<p[^>]*>(.*?)</p>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern NUM_ENTITY_PAT = Pattern.compile("&#(\\d+);");
    private static final Pattern HEX_ENTITY_PAT = Pattern.compile("&#x([0-9a-fA-F]+);");

    // 匹配 JUPAS 课程页中的 "Short Description" / "課程簡介" 完整多段区块，直到下一个同级标题或栏目
    private static final Pattern SHORT_DESC_SECTION_PAT = Pattern.compile(
            "(?:Short\\s+Description|Programme\\s+Description|Programme\\s+Overview|課程簡介|課程介紹|課程特色|課程目標)\\s*</(?:h[1-6]|th|dt|div|span|strong|b|p|label)>(.*?)(?=<(?:h[1-6]|section|table)\\b|(?:Programme\\s+Website|Tuition\\s+Fee|Enquiries|Admission\\s+Requirements|Interview|Video|Useful\\s+Links|Funding|Duration|課程網址|學費|查詢|入學要求|面試|影片|相關連結|修讀年期|資助類別)\\s*</|$)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    // 匹配区块形式的 "Tuition Fee" / "學費"
    private static final Pattern TUITION_SECTION_PAT = Pattern.compile(
            "(?:Tuition\\s+Fee|學費|学费)\\s*</(?:h[1-6]|th|dt|div|span|strong|b|p|label)>(.*?)(?=<(?:h[1-6]|section|tr)\\b|</(?:dl|tr|section)|$)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    // 匹配区块形式的 "Programme Website" / "課程網址"
    private static final Pattern WEBSITE_SECTION_PAT = Pattern.compile(
            "(?:Programme\\s+Website|Website|課程網址|課程網頁|項目網站)\\s*</(?:h[1-6]|th|dt|div|span|strong|b|p|label)>(.*?)(?=<(?:h[1-6]|section|tr)\\b|</(?:dl|tr|section)|$)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    private static final Pattern TUITION_INLINE_PAT = Pattern.compile(
            "HK\\$\\s*([\\d,]+)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EMAIL_PAT = Pattern.compile(
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"
    );
    private static final Pattern TEL_852_PAT = Pattern.compile(
            "\\(852\\)\\s*(\\d{4})[\\s-]?(\\d{4})"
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
        String contactEmail = "";
        String contactTel = "";

        if (!slug.isEmpty()) {
            String html = downloadPage(officialUrl, jupasLang, result);
            if (html != null && !html.isEmpty()) {
                result.put("fetchedLive", true);
                ParsedPage parsed = parseHtml(html);
                summary = parsed.summary;
                tuitionFee = parsed.tuitionFee;
                contactEmail = parsed.contactEmail;
                contactTel = parsed.contactTel;
                fields.addAll(parsed.fields);
                if (!parsed.pageTitle.isEmpty()) {
                    result.put("pageTitle", parsed.pageTitle);
                }

                // 若繁体页缺少完整 Short Description 或学费/联络方式，自动补充抓取英文原页
                if ("tc".equals(jupasLang) && (summary.isEmpty() || tuitionFee.isEmpty() || contactEmail.isEmpty() || contactTel.isEmpty())) {
                    String enUrl = "https://www.jupas.edu.hk/en/programme/" + slug + "/" + code + "/";
                    String enHtml = downloadPage(enUrl, "en", null);
                    if (enHtml != null && !enHtml.isEmpty()) {
                        ParsedPage enParsed = parseHtml(enHtml);
                        if (summary.isEmpty() && !enParsed.summary.isEmpty()) summary = enParsed.summary;
                        if (tuitionFee.isEmpty() && !enParsed.tuitionFee.isEmpty()) tuitionFee = enParsed.tuitionFee;
                        if (contactEmail.isEmpty() && !enParsed.contactEmail.isEmpty()) contactEmail = enParsed.contactEmail;
                        if (contactTel.isEmpty() && !enParsed.contactTel.isEmpty()) contactTel = enParsed.contactTel;
                    }
                }
            }
        }

        result.put("summary", summary);
        result.put("tuitionFee", tuitionFee);
        result.put("contactEmail", contactEmail);
        result.put("contactTel", contactTel);
        result.put("fields", fields);
        result.put("highlights", fields);

        Map<String, Object> immutable = Collections.unmodifiableMap(result);
        if (Boolean.TRUE.equals(result.get("fetchedLive")) && (!summary.isEmpty() || !tuitionFee.isEmpty() || !contactEmail.isEmpty() || !contactTel.isEmpty())) {
            cache.put(cacheKey, new CacheEntry(immutable, now + CACHE_TTL_MS));
        }
        return immutable;
    }

    private String downloadPage(String url, String jupasLang, Map<String, Object> metaOut) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en".equals(jupasLang) ? "en-US,en;q=0.9" : "zh-HK,zh;q=0.9,en;q=0.8")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (metaOut != null) metaOut.put("httpStatus", resp.statusCode());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300 && resp.body() != null) {
                return resp.body();
            }
        } catch (Exception ex) {
            if (metaOut != null) metaOut.put("fetchError", ex.getClass().getSimpleName());
        }
        return null;
    }

    private static class ParsedPage {
        String pageTitle = "";
        String summary = "";
        String tuitionFee = "";
        String contactEmail = "";
        String contactTel = "";
        String programmeWebsite = "";
        List<Map<String, String>> fields = new ArrayList<>();
    }

    private ParsedPage parseHtml(String html) {
        ParsedPage out = new ParsedPage();
        Matcher tm = TITLE_PAT.matcher(html);
        if (tm.find()) {
            out.pageTitle = cleanText(tm.group(1));
        }

        String body = SCRIPT_STYLE_PAT.matcher(html).replaceAll(" ");
        Set<String> seenLabels = new HashSet<>();

        // 1. 优先精准提取 Short Description / 課程簡介 的完整多段正文
        Matcher sdm = SHORT_DESC_SECTION_PAT.matcher(body);
        while (sdm.find()) {
            String candidate = htmlToParagraphs(sdm.group(1), 2200);
            if (isMeaningfulDescription(candidate)) {
                out.summary = candidate;
                break;
            }
        }

        // 2. 提取 <tr> 表格字段（支持多段保留）
        Matcher trm = TR_PAT.matcher(body);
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
                if (out.tuitionFee.isEmpty() && isTuitionLabel(lowerLabel, label)) {
                    out.tuitionFee = extractCleanTuition(val);
                }
                if (out.programmeWebsite.isEmpty() && isWebsiteLabel(lowerLabel, label)) {
                    String href = extractExternalHref(rawVal);
                    out.programmeWebsite = !href.isEmpty() ? href : (val.startsWith("http") ? val : "");
                }
                if (out.summary.isEmpty() && isSummaryLabel(lowerLabel, label)) {
                    String multi = htmlToParagraphs(rawVal, 2200);
                    if (isMeaningfulDescription(multi)) {
                        out.summary = multi;
                    }
                }
                if (out.fields.size() < 6 && label.length() <= 36 && val.length() <= 220 && isExtraField(label) && seenLabels.add(label)) {
                    out.fields.add(Map.of("label", label, "value", val));
                }
            }
        }

        // 3. 提取 <dl><dt>/<dd> 定义列表
        Matcher dlm = DL_PAIR_PAT.matcher(body);
        while (dlm.find()) {
            String label = cleanText(dlm.group(1));
            String rawVal = dlm.group(2);
            String val = cleanText(rawVal);
            if (label.isEmpty() || val.isEmpty()) continue;
            String lowerLabel = label.toLowerCase(Locale.ROOT);
            if (out.tuitionFee.isEmpty() && isTuitionLabel(lowerLabel, label)) {
                out.tuitionFee = extractCleanTuition(val);
            }
            if (out.programmeWebsite.isEmpty() && isWebsiteLabel(lowerLabel, label)) {
                String href = extractExternalHref(rawVal);
                out.programmeWebsite = !href.isEmpty() ? href : (val.startsWith("http") ? val : "");
            }
            if (out.summary.isEmpty() && isSummaryLabel(lowerLabel, label)) {
                String multi = htmlToParagraphs(rawVal, 2200);
                if (isMeaningfulDescription(multi)) {
                    out.summary = multi;
                }
            }
            if (out.fields.size() < 6 && label.length() <= 36 && val.length() <= 220 && isExtraField(label) && seenLabels.add(label)) {
                out.fields.add(Map.of("label", label, "value", val));
            }
        }

        // 4. 精准提取纯净学费（仅 HK$ + 数字）、含 @ 的单一电邮、(852) 8位电话
        String plainBody = cleanText(body);
        if (out.tuitionFee.isEmpty()) {
            Matcher tsm = TUITION_SECTION_PAT.matcher(body);
            if (tsm.find()) {
                out.tuitionFee = extractCleanTuition(cleanText(tsm.group(1)));
            }
        }
        if (out.tuitionFee.isEmpty()) {
            out.tuitionFee = extractCleanTuition(plainBody);
        }
        out.contactEmail = extractCleanEmail(plainBody);
        out.contactTel = extractCleanTel(plainBody);

        // 5. 若仍缺简介，收集正文中最长且非样板的多段 <p>（绝不返回单纯的大学校名）
        if (out.summary.isEmpty()) {
            List<String> goodParas = new ArrayList<>();
            Matcher pm = P_PAT.matcher(body);
            while (pm.find() && goodParas.size() < 3) {
                String ptxt = cleanText(pm.group(1));
                if (isMeaningfulDescription(ptxt)) {
                    goodParas.add(ptxt);
                }
            }
            if (!goodParas.isEmpty()) {
                out.summary = String.join("\n\n", goodParas);
            }
        }

        return out;
    }

    /**
     * 过滤掉只有大学校名（如 "The Hong Kong University of Science and Technology"）或 Cookie/版权提示的无效短文本。
     */
    private boolean isMeaningfulDescription(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.length() < 45) return false;
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.contains("cookie") || lower.contains("all rights reserved") || lower.contains("copyright") || t.contains("版權所有")) {
            return false;
        }
        // 纯大学名称通常无句号/逗号且较短
        if (t.length() < 80 && (lower.startsWith("the hong kong university") || lower.startsWith("the chinese university") || lower.startsWith("city university of hong kong") || lower.startsWith("hong kong baptist university") || lower.startsWith("lingnan university"))) {
            return false;
        }
        return true;
    }

    private String htmlToParagraphs(String rawHtml, int maxLen) {
        if (rawHtml == null || rawHtml.isEmpty()) return "";
        String withBreaks = BLOCK_BREAK_PAT.matcher(rawHtml).replaceAll("\n");
        String stripped = TAG_PAT.matcher(withBreaks).replaceAll(" ");
        stripped = decodeEntities(stripped);
        String[] rawLines = stripped.split("\\r?\\n");
        List<String> paras = new ArrayList<>();
        int totalLen = 0;
        for (String line : rawLines) {
            String cleaned = line.replaceAll("[ \\t\\f\\x0B]+", " ").trim();
            if (cleaned.length() < 12) continue;
            String lower = cleaned.toLowerCase(Locale.ROOT);
            if (lower.contains("cookie") || lower.contains("all rights reserved")) continue;
            if (totalLen + cleaned.length() > maxLen && !paras.isEmpty()) break;
            paras.add(cleaned);
            totalLen += cleaned.length();
        }
        return String.join("\n\n", paras);
    }

    private String extractCleanTuition(String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher m = TUITION_INLINE_PAT.matcher(text);
        if (m.find()) {
            return "HK$ " + m.group(1).trim();
        }
        return "";
    }

    private String extractCleanEmail(String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher m = EMAIL_PAT.matcher(text);
        String fallback = "";
        while (m.find()) {
            String email = m.group(0).trim();
            String lower = email.toLowerCase(Locale.ROOT);
            if (!lower.contains("jupas.edu.hk")) {
                return email;
            }
            if (fallback.isEmpty()) fallback = email;
        }
        return fallback;
    }

    private String extractCleanTel(String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher m = TEL_852_PAT.matcher(text);
        if (m.find()) {
            return "(852) " + m.group(1) + " " + m.group(2);
        }
        return "";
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
        if (isTuitionLabel(l, label) || isWebsiteLabel(l, label) || isSummaryLabel(l, label)) return false;
        return l.contains("intake") || l.contains("quota") || label.contains("學額") || label.contains("名額")
                || l.contains("duration") || label.contains("年期") || label.contains("修讀")
                || l.contains("interview") || label.contains("面試")
                || l.contains("funding") || label.contains("資助")
                || l.contains("degree") || label.contains("學位") || label.contains("資歷");
    }

    private String decodeEntities(String s) {
        if (s == null) return "";
        s = s.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&rsquo;", "'")
                .replace("&lsquo;", "'")
                .replace("&rdquo;", "\"")
                .replace("&ldquo;", "\"")
                .replace("&ndash;", "–")
                .replace("&mdash;", "—");
        Matcher nm = NUM_ENTITY_PAT.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (nm.find()) {
            try {
                int cp = Integer.parseInt(nm.group(1));
                nm.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
            } catch (Exception ignored) {
                nm.appendReplacement(sb, " ");
            }
        }
        nm.appendTail(sb);
        Matcher hm = HEX_ENTITY_PAT.matcher(sb.toString());
        StringBuffer sb2 = new StringBuffer();
        while (hm.find()) {
            try {
                int cp = Integer.parseInt(hm.group(1), 16);
                hm.appendReplacement(sb2, Matcher.quoteReplacement(new String(Character.toChars(cp))));
            } catch (Exception ignored) {
                hm.appendReplacement(sb2, " ");
            }
        }
        hm.appendTail(sb2);
        return sb2.toString();
    }

    private String cleanText(String raw) {
        if (raw == null) return "";
        String s = TAG_PAT.matcher(raw).replaceAll(" ");
        s = decodeEntities(s);
        return s.replaceAll("\\s+", " ").trim();
    }
}
