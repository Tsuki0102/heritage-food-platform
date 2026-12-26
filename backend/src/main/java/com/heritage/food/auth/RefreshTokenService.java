package com.heritage.food.auth;

import com.heritage.food.common.ApiException;
import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;

@Service
public class RefreshTokenService {
    private final JdbcTemplate jdbcTemplate;

    public RefreshTokenService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    void initializeSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS tb_auth_refresh_token (
                    id BIGINT NOT NULL AUTO_INCREMENT,
                    user_id BIGINT NOT NULL,
                    token_hash CHAR(64) NOT NULL,
                    expires_at DATETIME(6) NOT NULL,
                    created_at DATETIME(6) NOT NULL,
                    revoked_at DATETIME(6) NULL,
                    replaced_by_hash CHAR(64) NULL,
                    PRIMARY KEY (id),
                    UNIQUE KEY uk_auth_refresh_hash (token_hash),
                    KEY idx_auth_refresh_user (user_id, revoked_at, expires_at)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """);
    }

    public String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public void store(Long userId, String token, Instant expiresAt) {
        jdbcTemplate.update("INSERT INTO tb_auth_refresh_token " +
                        "(user_id, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?)",
                userId, hash(token), Timestamp.from(expiresAt), Timestamp.from(Instant.now()));
    }

    @Transactional
    public void rotate(String oldToken, String newToken, Instant newExpiresAt) {
        String oldHash = hash(oldToken);
        StoredToken stored = find(oldHash);
        if (stored == null || stored.revokedAt != null || stored.expiresAt.isBefore(Instant.now())) {
            throw ApiException.unauthorized("刷新令牌无效或已过期，请重新登录");
        }
        int changed = jdbcTemplate.update("UPDATE tb_auth_refresh_token " +
                        "SET revoked_at = ?, replaced_by_hash = ? WHERE token_hash = ? AND revoked_at IS NULL",
                Timestamp.from(Instant.now()), hash(newToken), oldHash);
        if (changed != 1) {
            throw ApiException.unauthorized("刷新令牌已被使用，请重新登录");
        }
        store(stored.userId, newToken, newExpiresAt);
    }

    public void revoke(String token) {
        jdbcTemplate.update("UPDATE tb_auth_refresh_token SET revoked_at = ? " +
                        "WHERE token_hash = ? AND revoked_at IS NULL",
                Timestamp.from(Instant.now()), hash(token));
    }

    private StoredToken find(String tokenHash) {
        return jdbcTemplate.query("SELECT user_id, expires_at, revoked_at FROM tb_auth_refresh_token WHERE token_hash = ?",
                resultSet -> resultSet.next() ? new StoredToken(
                        resultSet.getLong("user_id"),
                        resultSet.getTimestamp("expires_at").toInstant(),
                        resultSet.getTimestamp("revoked_at") == null ? null : resultSet.getTimestamp("revoked_at").toInstant()
                ) : null, tokenHash);
    }

    private record StoredToken(Long userId, Instant expiresAt, Instant revokedAt) { }
}
