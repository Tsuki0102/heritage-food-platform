package com.heritage.food.auth;

import com.heritage.food.common.ApiException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RefreshTokenServiceTest {
    private RefreshTokenService service;
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:refresh_tokens;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("DROP TABLE IF EXISTS tb_auth_refresh_token");
        service = new RefreshTokenService(jdbcTemplate);
        service.initializeSchema();
    }

    @Test
    void hashesRotatesAndPreventsRefreshTokenReplay() {
        Instant expiry = Instant.now().plus(1, ChronoUnit.HOURS);
        service.store(7L, "old-token", expiry);
        service.rotate("old-token", "new-token", expiry);

        assertThrows(ApiException.class, () -> service.rotate("old-token", "replay-token", expiry));
        service.rotate("new-token", "next-token", expiry);
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tb_auth_refresh_token", Integer.class));

        service.revoke("next-token");
        assertThrows(ApiException.class, () -> service.rotate("next-token", "revoked-token", expiry));
    }

    @Test
    void rejectsExpiredAndUnknownTokens() {
        service.store(7L, "expired-token", Instant.now().minus(1, ChronoUnit.MINUTES));
        assertThrows(ApiException.class, () -> service.rotate(
                "expired-token", "new-token", Instant.now().plus(1, ChronoUnit.HOURS)));
        assertThrows(ApiException.class, () -> service.rotate(
                "unknown-token", "new-token", Instant.now().plus(1, ChronoUnit.HOURS)));
    }

    @Test
    void storesOnlySha256Hash() {
        service.store(7L, "raw-refresh-token", Instant.now().plus(1, ChronoUnit.HOURS));
        String stored = jdbcTemplate.queryForObject(
                "SELECT token_hash FROM tb_auth_refresh_token", String.class);
        assertEquals(64, stored.length());
        assertEquals(service.hash("raw-refresh-token"), stored);
        assertNotEquals("raw-refresh-token", stored);
    }
}
