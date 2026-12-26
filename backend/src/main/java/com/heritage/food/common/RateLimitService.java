package com.heritage.food.common;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RateLimitService {
    private final Cache<String, AtomicInteger> counters = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1))
            .maximumSize(20_000)
            .build();

    public void checkMinuteLimit(String key, int maximumRequests) {
        int current = counters.get(key, ignored -> new AtomicInteger()).incrementAndGet();
        if (current > maximumRequests) {
            throw ApiException.tooManyRequests("请求过于频繁，请一分钟后重试");
        }
    }
}
