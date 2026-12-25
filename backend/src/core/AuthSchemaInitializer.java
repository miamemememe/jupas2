package jupas.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuthSchemaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthSchemaInitializer.class);
    private final JdbcTemplate jdbcTemplate;

    public AuthSchemaInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS users (" +
                    "id BIGINT PRIMARY KEY AUTO_INCREMENT," +
                    "username VARCHAR(64) NOT NULL UNIQUE," +
                    "email VARCHAR(255) NOT NULL UNIQUE," +
                    "password_hash VARCHAR(255) NOT NULL," +
                    "role ENUM('USER', 'ADMIN') NOT NULL DEFAULT 'USER'," +
                    "is_active TINYINT(1) NOT NULL DEFAULT 1," +
                    "created_at DATETIME DEFAULT CURRENT_TIMESTAMP" +
                    ") ENGINE=InnoDB"
            );
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS user_sessions (" +
                    "token VARCHAR(128) PRIMARY KEY," +
                    "user_id BIGINT NOT NULL," +
                    "role VARCHAR(16) NOT NULL," +
                    "expires_at DATETIME NOT NULL," +
                    "created_at DATETIME DEFAULT CURRENT_TIMESTAMP," +
                    "INDEX idx_session_user (user_id)," +
                    "INDEX idx_session_expires (expires_at)" +
                    ") ENGINE=InnoDB"
            );
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS user_saved_profiles (" +
                    "id BIGINT PRIMARY KEY AUTO_INCREMENT," +
                    "user_id BIGINT NOT NULL," +
                    "profile_name VARCHAR(128) NOT NULL," +
                    "payload_json JSON NOT NULL," +
                    "is_last_used TINYINT(1) NOT NULL DEFAULT 0," +
                    "created_at DATETIME DEFAULT CURRENT_TIMESTAMP," +
                    "updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP," +
                    "INDEX idx_saved_user (user_id)," +
                    "INDEX idx_saved_last_used (user_id, is_last_used)" +
                    ") ENGINE=InnoDB"
            );
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS rate_limit_windows (" +
                    "bucket_key VARCHAR(160) NOT NULL," +
                    "window_minute BIGINT NOT NULL," +
                    "hit_count INT NOT NULL DEFAULT 1," +
                    "updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP," +
                    "PRIMARY KEY (bucket_key, window_minute)," +
                    "INDEX idx_rl_window (window_minute)" +
                    ") ENGINE=InnoDB"
            );

            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS jupas_programmes_draft (" +
                    "draft_id BIGINT PRIMARY KEY AUTO_INCREMENT," +
                    "jupas_code VARCHAR(16) NOT NULL," +
                    "source_url VARCHAR(512) NULL," +
                    "review_status ENUM('DRAFT', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'DRAFT'," +
                    "reviewer VARCHAR(64) NULL," +
                    "payload_json JSON NOT NULL," +
                    "diff_summary_json JSON NULL," +
                    "created_at DATETIME DEFAULT CURRENT_TIMESTAMP," +
                    "reviewed_at DATETIME NULL," +
                    "INDEX idx_draft_status (review_status)," +
                    "INDEX idx_draft_code (jupas_code)" +
                    ") ENGINE=InnoDB"
            );
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS jupas_programme_profiles (" +
                    "jupas_code VARCHAR(16) PRIMARY KEY," +
                    "sample_size INT NOT NULL DEFAULT 0," +
                    "graduate_sample_size INT NOT NULL DEFAULT 0," +
                    "attributes_json JSON NOT NULL," +
                    "updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP" +
                    ") ENGINE=InnoDB"
            );

            // 检查 api_clients.role 字段是否存在
            Integer hasRoleCol = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'api_clients' AND COLUMN_NAME = 'role'",
                    Integer.class
            );
            if (hasRoleCol != null && hasRoleCol == 0) {
                jdbcTemplate.execute(
                        "ALTER TABLE api_clients ADD COLUMN role ENUM('CLIENT', 'ADMIN') NOT NULL DEFAULT 'CLIENT' AFTER api_key"
                );
            }

            // 确保默认客户端密钥存在
            jdbcTemplate.update(
                    "INSERT IGNORE INTO api_clients (client_name, api_key, role, rate_limit_per_min, is_active) VALUES " +
                    "('Web Frontend Default', 'rp-client-dev-key-2026', 'CLIENT', 120, 1)," +
                    "('Admin Console Key', 'rp-admin-dev-key-2026', 'ADMIN', 300, 1)"
            );

            // 仅当 users 表为空时初始化初始管理员与普通账号
            Integer userCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
            if (userCount != null && userCount == 0) {
                jdbcTemplate.update(
                        "INSERT IGNORE INTO users (username, email, password_hash, role, is_active) VALUES (?, ?, ?, 'ADMIN', 1)",
                        "admin", "admin@rightpick.local", PasswordUtil.hashPassword("Admin@2026")
                );
                jdbcTemplate.update(
                        "INSERT IGNORE INTO users (username, email, password_hash, role, is_active) VALUES (?, ?, ?, 'USER', 1)",
                        "student", "student@rightpick.local", PasswordUtil.hashPassword("Student@2026")
                );
            }

            jdbcTemplate.update("UPDATE jupas_programmes SET calculation_method_id = 2 WHERE jupas_code = 'JS6107' AND calculation_method_id > 37");
            jdbcTemplate.update("UPDATE jupas_weights SET calculation_method_id = 2 WHERE jupas_code = 'JS6107' AND calculation_method_id > 37");
            jdbcTemplate.update("UPDATE jupas_programmes SET calculation_method_id = 1 WHERE calculation_method_id > 37");
            jdbcTemplate.update("UPDATE jupas_weights SET calculation_method_id = 1 WHERE calculation_method_id > 37");
            jdbcTemplate.update("DELETE FROM jupas_calculation_methods WHERE calculation_method_id > 37");
        } catch (Exception e) {
            log.warn("AuthSchemaInitializer skipped or encountered error: {}", e.getMessage());
        }
    }
}
