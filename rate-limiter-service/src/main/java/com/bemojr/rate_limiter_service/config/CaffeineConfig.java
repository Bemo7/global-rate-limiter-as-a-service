package com.bemojr.rate_limiter_service.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Provides an in-memory Caffeine cache for the fallback rate limiter.
 * This cache holds recent request counts when the primary Redis path is unavailable.
 */
@Configuration
public class CaffeineConfig {
    /**
     * Creates a bounded cache with a short expiration window for fallback rate-limit tracking.
     */
    @Bean
    public Cache<String, Integer> localRateLimitCache() {
        return Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMinutes(1))
                .maximumSize(10000)
                .build();
    }
}