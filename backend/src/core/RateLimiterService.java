package jupas.core;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 商用级限流与真实客户端 IP 解析服务：
 * 1. 客户端 IP 解析：仅当 remoteAddr 位于 trusted-proxies 白名单时，才采信 X-Forwarded-For / X-Real-IP，
 *    既避免 Nginx/Cloudflare 反向代理后全站共享同一代理 IP，又防止公网伪造 Header 绕过限流。
 * 2. 限流存储双模式（通过 jupas.business.rate-limit-store 切换）：
 *    - memory（默认）：60 秒真滑动窗口 + 定期自动淘汰过期 Key + 50,000 上限保护（防内存泄漏）；
 *    - database（多实例横向扩展免 Redis）：基于 MySQL rate_limit_windows 表原子递增计数并清理旧窗口。
 */
@Service
public class RateLimiterService {

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_MEMORY_BUCKETS = 50_000;

    private final JupasBusinessConfig config;
    private final JdbcTemplate jdbcTemplate;
    private final ConcurrentHashMap<String, Deque<Long>> memoryBuckets = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanupMs = new AtomicLong(System.currentTimeMillis());

    public RateLimiterService(JupasBusinessConfig config, JdbcTemplate jdbcTemplate) {
        this.config = config;
        this.jdbcTemplate = jdbcTemplate;
    }

    public String resolveClientIp(HttpServletRequest req) {
        String remoteAddr = req.getRemoteAddr();
        Set<String> trusted = new HashSet<>(config.getTrustedProxies());
        if (remoteAddr != null && trusted.contains(remoteAddr)) {
            String xff = req.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                String[] parts = xff.split(",");
                // 从右向左取第一个非可信代理的真实客户端 IP，防客户端伪造左侧 XFF
                for (int i = parts.length - 1; i >= 0; i--) {
                    String candidate = parts[i].trim();
                    if (!candidate.isEmpty() && !trusted.contains(candidate)) {
                        return candidate;
                    }
                }
            }
            String realIp = req.getHeader("X-Real-IP");
            if (realIp != null && !realIp.isBlank()) {
                return realIp.trim();
            }
        }
        return remoteAddr != null ? remoteAddr : "unknown";
    }

    public boolean tryAcquire(String key, int maxPerMinute) {
        if (maxPerMinute <= 0 || maxPerMinute == Integer.MAX_VALUE) {
            return true;
        }
        if ("database".equalsIgnoreCase(config.getRateLimitStore())) {
            return tryAcquireDatabase(key, maxPerMinute);
        }
        return tryAcquireMemorySlidingWindow(key, maxPerMinute);
    }

    private boolean tryAcquireMemorySlidingWindow(String key, int maxPerMinute) {
        long now = System.currentTimeMillis();
        maybeCleanupMemory(now);

        if (memoryBuckets.size() >= MAX_MEMORY_BUCKETS && !memoryBuckets.containsKey(key)) {
            cleanupMemoryNow(now);
            if (memoryBuckets.size() >= MAX_MEMORY_BUCKETS) {
                return false;
            }
        }

        Deque<Long> timestamps = memoryBuckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            long cutoff = now - WINDOW_MS;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxPerMinute) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }

    private boolean tryAcquireDatabase(String key, int maxPerMinute) {
        long currentMinute = System.currentTimeMillis() / WINDOW_MS;
        String safeKey = key.length() > 160 ? key.substring(0, 160) : key;
        jdbcTemplate.update(
                "INSERT INTO rate_limit_windows (bucket_key, window_minute, hit_count) VALUES (?, ?, 1) " +
                "ON DUPLICATE KEY UPDATE hit_count = hit_count + 1",
                safeKey, currentMinute
        );
        Integer count = jdbcTemplate.queryForObject(
                "SELECT hit_count FROM rate_limit_windows WHERE bucket_key = ? AND window_minute = ?",
                Integer.class, safeKey, currentMinute
        );
        // 定期清理 5 分钟前的历史窗口记录
        long now = System.currentTimeMillis();
        long prev = lastCleanupMs.get();
        if (now - prev > WINDOW_MS && lastCleanupMs.compareAndSet(prev, now)) {
            jdbcTemplate.update("DELETE FROM rate_limit_windows WHERE window_minute < ?", currentMinute - 5);
        }
        return count != null && count <= maxPerMinute;
    }

    private void maybeCleanupMemory(long now) {
        long prev = lastCleanupMs.get();
        if (now - prev > WINDOW_MS && lastCleanupMs.compareAndSet(prev, now)) {
            cleanupMemoryNow(now);
        }
    }

    private void cleanupMemoryNow(long now) {
        long cutoff = now - WINDOW_MS;
        memoryBuckets.entrySet().removeIf(entry -> {
            Deque<Long> q = entry.getValue();
            synchronized (q) {
                while (!q.isEmpty() && q.peekFirst() <= cutoff) {
                    q.pollFirst();
                }
                return q.isEmpty();
            }
        });
    }
}
