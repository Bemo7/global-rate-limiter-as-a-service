package com.bemojr.rate_limiter_service.serviceImpl;

import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.repository.entity.Client;
import com.bemojr.rate_limiter_service.service.FallbackRateLimiter;
import com.github.benmanes.caffeine.cache.Cache;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Local fallback limiter used when the primary Redis-backed limiter is unavailable.
 * It keeps the service operational by applying a reduced in-memory quota while preserving basic protection.
 */
@Service
@RequiredArgsConstructor
public class FallbackRateLimiterImpl implements FallbackRateLimiter {
    private final Cache<String, Integer> cache;

    /**
     * Tracks requests in memory for the client and decides whether they are still allowed under the reduced fallback quota.
     */
    public RateLimitResponse check(Client client){
        String key = client.getId().toString();
        Integer current = cache.getIfPresent(key);

        if(current == null) current = 0;

        current++;
        cache.put(key, current);

        // during degraded mode, availability is prioritized while intentionally biasing toward protecting downstream API quotas
        long fallbackQuota = Math.max(1, client.getQuota() / 2);
        boolean allowed = current <= fallbackQuota;

        return RateLimitResponse.builder()
                .allowed(allowed)
                .remaining(Math.max(fallbackQuota - current, 0))
                .windowSeconds(client.getWindowSeconds())
                .build();
    }

}