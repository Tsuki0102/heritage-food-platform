package com.heritage.food.auth;

import com.heritage.food.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class VerificationCodeService {
    private static final int MAX_ATTEMPTS = 5;
    private final ConcurrentHashMap<String, CodeEntry> codes = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final long ttlSeconds;
    private final long resendCooldownSeconds;
    private final boolean exposeDevCode;

    public VerificationCodeService(
            @Value("${app.auth.code-ttl-seconds:300}") long ttlSeconds,
            @Value("${app.auth.code-resend-cooldown-seconds:10}") long resendCooldownSeconds,
            @Value("${app.auth.expose-dev-code:true}") boolean exposeDevCode) {
        this.ttlSeconds = ttlSeconds;
        this.resendCooldownSeconds = resendCooldownSeconds;
        this.exposeDevCode = exposeDevCode;
    }

    public IssuedCode issue(String phone) {
        Instant now = Instant.now();
        CodeEntry previous = codes.get(phone);
        if (previous != null && now.isBefore(previous.lastSentAt.plusSeconds(resendCooldownSeconds))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "CODE_SEND_TOO_FREQUENT", "验证码发送过于频繁，请稍后再试");
        }
        String code = String.format("%06d", random.nextInt(1_000_000));
        codes.put(phone, new CodeEntry(code, now.plusSeconds(ttlSeconds), now, 0));
        codes.entrySet().removeIf(entry -> entry.getValue().expiresAt.plusSeconds(3600).isBefore(now));
        return new IssuedCode(exposeDevCode ? code : null, (int) ttlSeconds);
    }

    public void verify(String phone, String candidate) {
        CodeEntry entry = codes.get(phone);
        if (entry == null || Instant.now().isAfter(entry.expiresAt)) {
            codes.remove(phone);
            throw ApiException.unauthorized("验证码已失效，请重新获取");
        }
        boolean matches = MessageDigest.isEqual(entry.code.getBytes(StandardCharsets.UTF_8),
                candidate.getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            int attempts = entry.attempts + 1;
            if (attempts >= MAX_ATTEMPTS) {
                codes.remove(phone);
            } else {
                codes.put(phone, new CodeEntry(entry.code, entry.expiresAt, entry.lastSentAt, attempts));
            }
            throw ApiException.unauthorized("验证码不正确");
        }
        codes.remove(phone);
    }

    public record IssuedCode(String devCode, int expiresInSeconds) { }
    private record CodeEntry(String code, Instant expiresAt, Instant lastSentAt, int attempts) { }
}
