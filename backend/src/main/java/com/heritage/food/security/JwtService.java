package com.heritage.food.security;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class JwtService {
    private final String issuer;
    private final String secret;
    private final long accessTtlSeconds;
    private final long refreshTtlSeconds;
    private JwtEncoder encoder;
    private JwtDecoder decoder;

    public JwtService(
            @Value("${app.security.jwt.issuer:heritage-food-platform}") String issuer,
            @Value("${app.security.jwt.secret}") String secret,
            @Value("${app.security.jwt.access-ttl-seconds:7200}") long accessTtlSeconds,
            @Value("${app.security.jwt.refresh-ttl-seconds:2592000}") long refreshTtlSeconds) {
        this.issuer = issuer;
        this.secret = secret;
        this.accessTtlSeconds = accessTtlSeconds;
        this.refreshTtlSeconds = refreshTtlSeconds;
    }

    @PostConstruct
    void initialize() {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("APP_JWT_SECRET must contain at least 32 bytes");
        }
        SecretKey key = new SecretKeySpec(keyBytes, "HmacSHA256");
        encoder = NimbusJwtEncoder.withSecretKey(key).build();
        decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    public String createAccessToken(Long userId, String phone, List<String> roles) {
        return createToken(userId, phone, roles, "access", accessTtlSeconds);
    }

    public String createRefreshToken(Long userId) {
        return createToken(userId, null, List.of(), "refresh", refreshTtlSeconds);
    }

    public Jwt decode(String token, String expectedType) {
        try {
            Jwt jwt = decoder.decode(token);
            if (!expectedType.equals(jwt.getClaimAsString("type"))) {
                throw new JwtException("Unexpected token type");
            }
            return jwt;
        } catch (JwtException | IllegalArgumentException exception) {
            throw new JwtException("Invalid or expired token", exception);
        }
    }

    public long getAccessTtlSeconds() {
        return accessTtlSeconds;
    }

    private String createToken(Long userId, String phone, List<String> roles, String type, long ttlSeconds) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(ttlSeconds))
                .claim("type", type)
                .claim("roles", roles);
        if (phone != null) {
            claims.claim("phone", phone);
        }
        return encoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue();
    }
}
