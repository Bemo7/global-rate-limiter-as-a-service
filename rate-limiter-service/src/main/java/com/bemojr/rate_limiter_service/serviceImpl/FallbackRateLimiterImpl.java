package com.bemojr.rate_limiter_service.serviceImpl;

import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.repository.dao.ClientRepository;
import com.bemojr.rate_limiter_service.repository.entity.Client;
import com.bemojr.rate_limiter_service.service.FallbackRateLimiter;
import com.github.benmanes.caffeine.cache.Cache;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/**
 * Local fallback limiter used when the primary Redis-backed limiter is unavailable.
 * It keeps the service operational by applying a reduced in-memory quota while preserving basic protection.
 */
@Service
@RequiredArgsConstructor
public class FallbackRateLimiterImpl implements FallbackRateLimiter {
    private final Cache<String, Object> cache;
    private final ClientRepository clientRepository;
    private final Clock clock;

    /**
     * Tracks requests in memory for the client and decides whether they are still allowed under the reduced fallback quota.
     */
    public RateLimitResponse check(UUID clientId){
        Client client = (Client) cache.asMap().computeIfAbsent(clientId.toString(), (key) -> {
            // Find client
            return clientRepository.findById(clientId).orElse(null);
        });

        if (Objects.isNull(client)) {
            throw new EntityNotFoundException("Failed to find client");
        }

        double normalizedWindowSeconds = (clock.millis() / 1000.0) / client.getWindowSeconds();
        long windowIndex = (long) normalizedWindowSeconds;
        long retryAfter = (long) (client.getWindowSeconds() * (1.0 - (normalizedWindowSeconds - windowIndex)));

        String key = client.getId() + ":" + windowIndex;
        int current = (Integer) cache.asMap().merge(key, 1, (a, b) -> (int) a + (int) b);

        // during degraded mode, availability is prioritized while intentionally biasing toward protecting downstream API quotas
        long fallbackQuota = Math.max(1, client.getQuota() / 2);
        boolean allowed = current <= fallbackQuota;

        return RateLimitResponse.builder()
                .allowed(allowed)
                .remaining(Math.max(fallbackQuota - current, 0))
                .windowSeconds(client.getWindowSeconds())
                .max(client.getQuota())
                .retryAfter(retryAfter)
                .build();
    }

}