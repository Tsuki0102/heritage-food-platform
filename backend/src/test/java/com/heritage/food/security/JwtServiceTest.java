package com.heritage.food.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService("heritage-test", "0123456789abcdef0123456789abcdef-test-key", 300, 600);
        jwtService.initialize();
    }

    @Test
    void createsVerifiableAccessAndRefreshTokens() {
        String access = jwtService.createAccessToken(42L, "13800000000", List.of("USER"));
        String refresh = jwtService.createRefreshToken(42L);

        Jwt decoded = jwtService.decode(access, "access");
        assertEquals("42", decoded.getSubject());
        assertEquals("heritage-test", decoded.getClaimAsString("iss"));
        assertEquals(List.of("USER"), decoded.getClaimAsStringList("roles"));
        assertEquals("42", jwtService.decode(refresh, "refresh").getSubject());
        assertNotEquals(access, refresh);
    }

    @Test
    void rejectsWrongTokenTypeAndMalformedTokens() {
        String refresh = jwtService.createRefreshToken(42L);
        assertThrows(JwtException.class, () -> jwtService.decode(refresh, "access"));
        assertThrows(JwtException.class, () -> jwtService.decode("not-a-jwt", "access"));
    }
}
