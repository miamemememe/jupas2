package jupas.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jupas.core.JupasBusinessConfig;
import jupas.core.RateLimiterService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 统一鉴权、角色隔离（RBAC）与限流过滤器：
 * 1. 支持两种凭证：
 *    - Authorization: Bearer <session_token>（登录态，角色 USER / ADMIN）
 *    - X-API-Key: <api_key>（应用密钥，角色 CLIENT / ADMIN，带 60 秒本地缓存降低 DB 压力）
 * 2. 严格角色隔离：
 *    - /v1/health、/v1/auth/login、/v1/auth/register 免鉴权；
 *    - /v1/user/**、/v1/auth/me、/v1/auth/logout 强制要求有效用户登录 Bearer Token；
 *    - /v1/admin/** 与 GET /v1/jupas/questionnaire 强制要求 ADMIN 角色（无视 api-key-auth-enabled 开关，普通用户/前端 Key 一律 403）；
 *    - 其余 /v1/jupas/** 在 api-key-auth-enabled=true（默认开启）时校验有效 X-API-Key 或 Bearer Token。
 * 3. 结合 RateLimiterService 实现可信代理真实 IP 解析与滑动窗口/数据库分布式限流。
 */
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    public static final String ATTR_USER_ID = "authUserId";
    public static final String ATTR_USERNAME = "authUsername";
    public static final String ATTR_ROLE = "authRole";

    private static final int AI_CHAT_DEFAULT_RPM = 20;
    private static final long API_KEY_CACHE_TTL_MS = 60_000L;

    private final JupasBusinessConfig config;
    private final JdbcTemplate jdbcTemplate;
    private final RateLimiterService rateLimiter;
    private final ConcurrentHashMap<String, CachedApiClient> apiKeyCache = new ConcurrentHashMap<>();

    private record CachedApiClient(String role, int rateLimitPerMin, long cachedAtMs) {}

    public ApiKeyFilter(JupasBusinessConfig config, JdbcTemplate jdbcTemplate, RateLimiterService rateLimiter) {
        this.config = config;
        this.jdbcTemplate = jdbcTemplate;
        this.rateLimiter = rateLimiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String uri = req.getRequestURI();
        String method = req.getMethod();

        // 放行非 /v1 路由、CORS 预检与公开接口
        if (!uri.startsWith("/v1/")
                || "OPTIONS".equalsIgnoreCase(method)
                || "/v1/health".equals(uri)
                || "/v1/auth/login".equals(uri)
                || "/v1/auth/register".equals(uri)) {
            chain.doFilter(req, res);
            return;
        }

        String clientIp = rateLimiter.resolveClientIp(req);
        String callerId = clientIp;
        String resolvedRole = null;
        int limitPerMin = Integer.MAX_VALUE;
        boolean authenticatedUser = false;

        // 1. 优先尝试解析用户登录 Bearer Token
        String authHeader = req.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            if (!token.isEmpty()) {
                List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                        "SELECT s.user_id, u.username, s.role, s.expires_at " +
                        "FROM user_sessions s JOIN users u ON s.user_id = u.id " +
                        "WHERE s.token = ? AND u.is_active = 1 LIMIT 1",
                        token
                );
                if (!rows.isEmpty()) {
                    Map<String, Object> row = rows.get(0);
                    Object expObj = row.get("expires_at");
                    LocalDateTime expiresAt = (expObj instanceof LocalDateTime ldt)
                            ? ldt
                            : (expObj instanceof Timestamp ts ? ts.toLocalDateTime() : null);
                    if (expiresAt != null && expiresAt.isAfter(LocalDateTime.now())) {
                        Long userId = ((Number) row.get("user_id")).longValue();
                        String username = String.valueOf(row.get("username"));
                        String role = String.valueOf(row.get("role"));
                        req.setAttribute(ATTR_USER_ID, userId);
                        req.setAttribute(ATTR_USERNAME, username);
                        req.setAttribute(ATTR_ROLE, role);
                        resolvedRole = role;
                        callerId = "user:" + userId;
                        limitPerMin = 120;
                        authenticatedUser = true;
                    }
                }
            }
        }

        // 2. 若未携带有效 Bearer Token，则尝试解析 X-API-Key
        String apiKey = req.getHeader("X-API-Key");
        if (resolvedRole == null && apiKey != null && !apiKey.isBlank()) {
            CachedApiClient client = lookupApiClient(apiKey.trim());
            if (client != null) {
                resolvedRole = client.role();
                callerId = "key:" + apiKey.trim();
                limitPerMin = client.rateLimitPerMin();
                req.setAttribute(ATTR_ROLE, resolvedRole);
            }
        }

        // 3. 路由级权限控制（RBAC）
        boolean requiresUserLogin = uri.startsWith("/v1/user/")
                || "/v1/auth/me".equals(uri)
                || "/v1/auth/logout".equals(uri);
        boolean requiresAdmin = uri.startsWith("/v1/admin/")
                || ("GET".equalsIgnoreCase(method) && "/v1/jupas/questionnaire".equals(uri));

        if (requiresUserLogin && !authenticatedUser) {
            writeJsonError(res, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED", "请先登录后再访问此接口");
            return;
        }

        if (requiresAdmin) {
            if (resolvedRole == null) {
                writeJsonError(res, HttpServletResponse.SC_UNAUTHORIZED, "ADMIN_AUTH_REQUIRED", "管理接口需要管理员账号或管理员 API Key 鉴权");
                return;
            }
            if (!"ADMIN".equalsIgnoreCase(resolvedRole)) {
                writeJsonError(res, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "权限不足：当前凭证角色为 " + resolvedRole + "，仅 ADMIN 可访问");
                return;
            }
        } else if (config.isApiKeyAuthEnabled() && resolvedRole == null) {
            writeJsonError(res, HttpServletResponse.SC_UNAUTHORIZED, "MISSING_OR_INVALID_CREDENTIALS", "缺少有效的 X-API-Key 或登录 Bearer Token");
            return;
        }

        // 4. 限流检查（AI 追分接口额外施加单调用方每分钟 20 次上限）
        boolean isAiChat = uri.startsWith("/v1/jupas/ai-chat");
        int effectiveLimit = isAiChat ? Math.min(limitPerMin, AI_CHAT_DEFAULT_RPM) : limitPerMin;
        if (effectiveLimit < Integer.MAX_VALUE) {
            String bucketKey = callerId + (isAiChat ? ":ai" : ":std");
            if (!rateLimiter.tryAcquire(bucketKey, effectiveLimit)) {
                writeJsonError(res, 429, "RATE_LIMIT_EXCEEDED", "请求过于频繁，请 1 分钟后重试（上限 " + effectiveLimit + " 次/分钟）");
                return;
            }
        }

        chain.doFilter(req, res);
    }

    private CachedApiClient lookupApiClient(String apiKey) {
        long now = System.currentTimeMillis();
        CachedApiClient cached = apiKeyCache.get(apiKey);
        if (cached != null && now - cached.cachedAtMs() < API_KEY_CACHE_TTL_MS) {
            return cached;
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT role, rate_limit_per_min FROM api_clients WHERE api_key = ? AND is_active = 1 LIMIT 1",
                apiKey
        );
        if (rows.isEmpty()) {
            apiKeyCache.remove(apiKey);
            return null;
        }
        Map<String, Object> row = rows.get(0);
        String role = row.get("role") != null ? String.valueOf(row.get("role")) : "CLIENT";
        Object rpm = row.get("rate_limit_per_min");
        int limit = (rpm instanceof Number n && n.intValue() > 0) ? n.intValue() : 60;
        CachedApiClient fresh = new CachedApiClient(role, limit, now);
        apiKeyCache.put(apiKey, fresh);
        return fresh;
    }

    private void writeJsonError(HttpServletResponse res, int status, String code, String msg) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json;charset=UTF-8");
        String escapedMsg = msg == null ? "" : msg.replace("\\", "\\\\").replace("\"", "\\\"");
        res.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + escapedMsg + "\",\"data\":null}");
    }
}
