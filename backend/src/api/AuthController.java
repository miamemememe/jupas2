package jupas.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jupas.api.JupasDtos.ApiResponse;
import jupas.core.JupasBusinessConfig;
import jupas.core.PasswordUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 用户认证与多套输入组合云端保存控制器：
 * - 支持账号注册、登录（PBKDF2 校验 + 数据库会话 Token）、登出、获取当前用户；
 * - 支持每个用户保存多套 DSE 成绩/偏好组合，并自动记录“最后一次保存/使用”的默认组合。
 */
@RestController
@RequestMapping("/v1")
@Tag(name = "RightPick Auth & Saved Profiles API", description = "用户登录认证与多套输入组合云端缓存接口")
public class AuthController {

    private final JdbcTemplate jdbcTemplate;
    private final JupasBusinessConfig config;
    private final ObjectMapper objectMapper;

    public AuthController(JdbcTemplate jdbcTemplate, JupasBusinessConfig config, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.config = config;
        this.objectMapper = objectMapper;
    }

    public record RegisterRequest(
            @NotBlank String username,
            @NotBlank String email,
            @NotBlank String password
    ) {}

    public record LoginRequest(
            @NotBlank String account,
            @NotBlank String password
    ) {}

    public record SaveProfileRequest(
            Long id,
            @NotBlank String profileName,
            @NotNull Map<String, Object> payload
    ) {}

    @PostMapping("/auth/register")
    @Operation(summary = "用户注册（默认创建普通 USER 账号并自动签发登录 Token）")
    public ResponseEntity<ApiResponse<Map<String, Object>>> register(@Valid @RequestBody RegisterRequest req) {
        String username = req.username().trim();
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (username.length() < 3 || username.length() > 32) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_USERNAME", "用户名长度需在 3~32 个字符之间"));
        }
        if (req.password().length() < 6) {
            return ResponseEntity.badRequest().body(ApiResponse.error("WEAK_PASSWORD", "密码长度不能少于 6 位"));
        }

        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username = ? OR email = ?",
                Integer.class, username, email
        );
        if (exists != null && exists > 0) {
            return ResponseEntity.status(409).body(ApiResponse.error("USER_EXISTS", "用户名或邮箱已被注册"));
        }

        String hash = PasswordUtil.hashPassword(req.password());
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO users (username, email, password_hash, role, is_active) VALUES (?, ?, ?, 'USER', 1)",
                    Statement.RETURN_GENERATED_KEYS
            );
            ps.setString(1, username);
            ps.setString(2, email);
            ps.setString(3, hash);
            return ps;
        }, keyHolder);

        Long userId = keyHolder.getKey().longValue();
        String token = createSession(userId, "USER");
        return ResponseEntity.ok(ApiResponse.ok(buildAuthResponse(token, userId, username, email, "USER")));
    }

    @PostMapping("/auth/login")
    @Operation(summary = "用户登录（支持用户名或邮箱 + 密码，返回 Bearer Token）")
    public ResponseEntity<ApiResponse<Map<String, Object>>> login(@Valid @RequestBody LoginRequest req) {
        String account = req.account().trim();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, username, email, password_hash, role, is_active FROM users WHERE username = ? OR email = ? LIMIT 1",
                account, account.toLowerCase(Locale.ROOT)
        );
        if (rows.isEmpty()) {
            return ResponseEntity.status(401).body(ApiResponse.error("INVALID_CREDENTIALS", "账号或密码错误"));
        }
        Map<String, Object> user = rows.get(0);
        Object activeObj = user.get("is_active");
        boolean active = activeObj instanceof Boolean b ? b : (activeObj instanceof Number n && n.intValue() == 1);
        if (!active) {
            return ResponseEntity.status(403).body(ApiResponse.error("ACCOUNT_DISABLED", "账号已停用"));
        }
        String storedHash = String.valueOf(user.get("password_hash"));
        if (!PasswordUtil.verifyPassword(req.password(), storedHash)) {
            return ResponseEntity.status(401).body(ApiResponse.error("INVALID_CREDENTIALS", "账号或密码错误"));
        }

        Long userId = ((Number) user.get("id")).longValue();
        String username = String.valueOf(user.get("username"));
        String email = String.valueOf(user.get("email"));
        String role = String.valueOf(user.get("role"));
        String token = createSession(userId, role);

        return ResponseEntity.ok(ApiResponse.ok(buildAuthResponse(token, userId, username, email, role)));
    }

    @PostMapping("/auth/logout")
    @Operation(summary = "退出登录并注销当前会话 Token")
    public ApiResponse<Map<String, Object>> logout(HttpServletRequest req) {
        String authHeader = req.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            jdbcTemplate.update("DELETE FROM user_sessions WHERE token = ?", token);
        }
        return ApiResponse.ok(Map.of("loggedOut", true));
    }

    @GetMapping("/auth/me")
    @Operation(summary = "获取当前登录用户信息")
    public ApiResponse<Map<String, Object>> me(HttpServletRequest req) {
        Long userId = (Long) req.getAttribute(ApiKeyFilter.ATTR_USER_ID);
        Map<String, Object> user = jdbcTemplate.queryForMap(
                "SELECT id, username, email, role, created_at FROM users WHERE id = ?",
                userId
        );
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", ((Number) user.get("id")).longValue());
        out.put("username", user.get("username"));
        out.put("email", user.get("email"));
        out.put("role", user.get("role"));
        out.put("createdAt", user.get("created_at"));
        return ApiResponse.ok(out);
    }

    @GetMapping("/user/profiles")
    @Operation(summary = "获取当前用户保存的所有输入组合及默认最后一次使用组合")
    public ApiResponse<Map<String, Object>> listProfiles(HttpServletRequest req) throws Exception {
        Long userId = (Long) req.getAttribute(ApiKeyFilter.ATTR_USER_ID);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, profile_name, payload_json, is_last_used, created_at, updated_at " +
                "FROM user_saved_profiles WHERE user_id = ? ORDER BY is_last_used DESC, updated_at DESC",
                userId
        );
        List<Map<String, Object>> items = new ArrayList<>();
        Map<String, Object> lastUsed = null;
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = toProfileDto(row);
            items.add(item);
            if (Boolean.TRUE.equals(item.get("isLastUsed")) && lastUsed == null) {
                lastUsed = item;
            }
        }
        if (lastUsed == null && !items.isEmpty()) {
            lastUsed = items.get(0);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("count", items.size());
        out.put("lastUsedProfile", lastUsed);
        out.put("items", items);
        return ApiResponse.ok(out);
    }

    @PostMapping("/user/profiles")
    @Transactional
    @Operation(summary = "保存新组合或更新已有组合，并自动设为最后一次使用的默认组合")
    public ApiResponse<Map<String, Object>> saveProfile(
            HttpServletRequest req,
            @Valid @RequestBody SaveProfileRequest body
    ) throws Exception {
        Long userId = (Long) req.getAttribute(ApiKeyFilter.ATTR_USER_ID);
        String name = body.profileName().trim();
        String payloadJson = objectMapper.writeValueAsString(body.payload());

        jdbcTemplate.update("UPDATE user_saved_profiles SET is_last_used = 0 WHERE user_id = ?", userId);

        Long profileId = body.id();
        if (profileId != null) {
            int updated = jdbcTemplate.update(
                    "UPDATE user_saved_profiles SET profile_name = ?, payload_json = ?, is_last_used = 1, updated_at = NOW() " +
                    "WHERE id = ? AND user_id = ?",
                    name, payloadJson, profileId, userId
            );
            if (updated == 0) {
                throw new NoSuchElementException("未找到该保存组合或无权修改：" + profileId);
            }
        } else {
            KeyHolder kh = new GeneratedKeyHolder();
            jdbcTemplate.update(con -> {
                PreparedStatement ps = con.prepareStatement(
                        "INSERT INTO user_saved_profiles (user_id, profile_name, payload_json, is_last_used) VALUES (?, ?, ?, 1)",
                        Statement.RETURN_GENERATED_KEYS
                );
                ps.setLong(1, userId);
                ps.setString(2, name);
                ps.setString(3, payloadJson);
                return ps;
            }, kh);
            profileId = kh.getKey().longValue();
        }

        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT id, profile_name, payload_json, is_last_used, created_at, updated_at " +
                "FROM user_saved_profiles WHERE id = ?",
                profileId
        );
        return ApiResponse.ok(toProfileDto(saved));
    }

    @PostMapping("/user/profiles/{id}/activate")
    @Transactional
    @Operation(summary = "切换指定保存组合为最后一次使用的默认组合")
    public ApiResponse<Map<String, Object>> activateProfile(HttpServletRequest req, @PathVariable Long id) throws Exception {
        Long userId = (Long) req.getAttribute(ApiKeyFilter.ATTR_USER_ID);
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_saved_profiles WHERE id = ? AND user_id = ?",
                Integer.class, id, userId
        );
        if (exists == null || exists == 0) {
            throw new NoSuchElementException("未找到该保存组合：" + id);
        }
        jdbcTemplate.update("UPDATE user_saved_profiles SET is_last_used = 0 WHERE user_id = ?", userId);
        jdbcTemplate.update("UPDATE user_saved_profiles SET is_last_used = 1, updated_at = NOW() WHERE id = ? AND user_id = ?", id, userId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT id, profile_name, payload_json, is_last_used, created_at, updated_at FROM user_saved_profiles WHERE id = ?",
                id
        );
        return ApiResponse.ok(toProfileDto(row));
    }

    @DeleteMapping("/user/profiles/{id}")
    @Transactional
    @Operation(summary = "删除指定保存组合")
    public ApiResponse<Map<String, Object>> deleteProfile(HttpServletRequest req, @PathVariable Long id) {
        Long userId = (Long) req.getAttribute(ApiKeyFilter.ATTR_USER_ID);
        int deleted = jdbcTemplate.update("DELETE FROM user_saved_profiles WHERE id = ? AND user_id = ?", id, userId);
        if (deleted == 0) {
            throw new NoSuchElementException("未找到该保存组合：" + id);
        }
        // 若删掉了默认组合，自动将最近更新的一条设为默认
        Integer hasDefault = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_saved_profiles WHERE user_id = ? AND is_last_used = 1",
                Integer.class, userId
        );
        if (hasDefault == null || hasDefault == 0) {
            jdbcTemplate.update(
                    "UPDATE user_saved_profiles SET is_last_used = 1 WHERE id = (" +
                    "SELECT t.id FROM (SELECT id FROM user_saved_profiles WHERE user_id = ? ORDER BY updated_at DESC LIMIT 1) t)",
                    userId
            );
        }
        return ApiResponse.ok(Map.of("deletedId", id));
    }

    private String createSession(Long userId, String role) {
        String token = PasswordUtil.generateSessionToken();
        LocalDateTime expiresAt = LocalDateTime.now().plusHours(Math.max(1, config.getSessionTtlHours()));
        jdbcTemplate.update(
                "INSERT INTO user_sessions (token, user_id, role, expires_at) VALUES (?, ?, ?, ?)",
                token, userId, role, Timestamp.valueOf(expiresAt)
        );
        return token;
    }

    private Map<String, Object> buildAuthResponse(String token, Long id, String username, String email, String role) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", id);
        user.put("username", username);
        user.put("email", email);
        user.put("role", role);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", token);
        out.put("user", user);
        return out;
    }

    private Map<String, Object> toProfileDto(Map<String, Object> row) throws Exception {
        Object flag = row.get("is_last_used");
        boolean isLast = flag instanceof Boolean b ? b : (flag instanceof Number n && n.intValue() == 1);
        String rawJson = row.get("payload_json") != null ? String.valueOf(row.get("payload_json")) : "{}";
        Map<String, Object> payload = objectMapper.readValue(rawJson, new TypeReference<Map<String, Object>>() {});
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", ((Number) row.get("id")).longValue());
        item.put("profileName", row.get("profile_name"));
        item.put("payload", payload);
        item.put("isLastUsed", isLast);
        item.put("createdAt", row.get("created_at"));
        item.put("updatedAt", row.get("updated_at"));
        return item;
    }
}
