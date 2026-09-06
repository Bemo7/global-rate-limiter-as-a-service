package com.bemojr.rate_limiter_service.serviceImpl;

import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.service.RateLimitService;
import com.bemojr.rate_limiter_service.service.RedisRateLimiterService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.UUID;

/**
 * Core rate-limiting service that combines Redis-backed enforcement with event publication.
 * It loads client configuration, evaluates the request against the configured quota, and emits analytics events for approved requests.
 */
@Service
@RequiredArgsConstructor
public class RateLimitServiceImpl implements RateLimitService {
    private final RedisRateLimiterService redisRateLimiterService;

    /**
     * Checks whether a client is allowed to proceed based on current quota usage.
     * The method uses a short-lived cache for client configuration and publishes an event for allowed requests.
     */
    public RateLimitResponse check(UUID clientId){
         return redisRateLimiterService.executeRedisLimiter(clientId);
    }
}