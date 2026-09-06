package com.bemojr.rate_limiter_service.service;

import com.bemojr.rate_limiter_service.dto.RateLimitResponse;

import java.util.UUID;

public interface RedisRateLimiterService {
    RateLimitResponse executeRedisLimiter(UUID clientId);
}
