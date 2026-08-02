package com.bemojr.rate_limiter_service.serviceImpl;

import com.bemojr.core.event.RequestApprovedEvent;
import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.kafka.producer.AnalyticsProducer;
import com.bemojr.rate_limiter_service.repository.dao.ClientRepository;
import com.bemojr.rate_limiter_service.repository.entity.Client;
import com.bemojr.rate_limiter_service.service.FallbackRateLimiter;
import com.bemojr.rate_limiter_service.service.RateLimitService;
import com.bemojr.rate_limiter_service.util.RedisKeyGenerator;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Core rate-limiting service that combines Redis-backed enforcement with event publication.
 * It loads client configuration, evaluates the request against the configured quota, and emits analytics events for approved requests.
 */
@Service
@RequiredArgsConstructor
public class RateLimitServiceImpl implements RateLimitService {
    private final ClientRepository repository;
    private final RedisTemplate<String, Object> redisTemplate;      // cache
    private final StringRedisTemplate stringRedisTemplate;          // rate limiter
    private final RedisScript<Long> rateLimiterScript;
    private final RedisKeyGenerator keyGenerator;
    private final AnalyticsProducer producer;
    private final FallbackRateLimiter fallback;

    private final int CLIENT_CONFIG_CACHE_DURATION = 3 * 60 * 1000 ;

    /**
     * Checks whether a client is allowed to proceed based on current quota usage.
     * The method uses a short-lived cache for client configuration and publishes an event for allowed requests.
     */
    public RateLimitResponse check(UUID clientId){
        long start = System.currentTimeMillis();

        ValueOperations<String, Object> valueOperations = redisTemplate.opsForValue();
        String clientConfigKey = keyGenerator.clientConfigKey(clientId);
        Client client = (Client) valueOperations.getAndExpire(clientConfigKey, Duration.ofMillis(CLIENT_CONFIG_CACHE_DURATION));

        // If cached client configuration is null, fetch client configuration from the datasource
        if (Objects.isNull(client)) {
            client = repository.findById(clientId).orElseThrow();
            valueOperations.set(clientConfigKey, client, Duration.ofMillis(CLIENT_CONFIG_CACHE_DURATION));
        }

        Long current = Optional.ofNullable(executeRedisLimiter(client)).orElse(0L);

//        if (current == null) current = 0L;

        boolean allowed = current <= client.getQuota();
        long remaining = Math.max(client.getQuota() - current, 0);

        long latency = System.currentTimeMillis() - start;

        if (allowed) {
            producer.publish(
                    RequestApprovedEvent.builder()
                            .clientId(clientId)
                            .endpoint("/rate-limit/check")
                            .latency(latency)
                            .requestTime(LocalDateTime.now())
                            .build()
            );
        }

        return RateLimitResponse.builder()
                .allowed(allowed)
                .remaining(remaining)
                .windowSeconds(client.getWindowSeconds())
                .build();
    }

    /**
     * Executes the Redis Lua script that atomically increments request count for the client window.
     * If Redis becomes unavailable, the circuit breaker routes execution to the fallback implementation.
     */
    @CircuitBreaker(name="redisLimiter", fallbackMethod="fallbackCheck")
    private Long executeRedisLimiter(Client client) {
        String rateLimitKey = keyGenerator.rateLimitKey(client.getId());
        return stringRedisTemplate.execute(
                rateLimiterScript,
                Collections.singletonList(rateLimitKey),
                client.getWindowSeconds().toString()
        );
    }

    /**
     * Fallback path used when Redis-based rate limiting is degraded or unavailable.
     * It preserves availability by enforcing a reduced local quota with an in-memory cache.
     */
    private RateLimitResponse fallbackCheck(UUID clientId, Exception ex){
        // Find client
        Client client = repository.findById(clientId).orElseThrow();
        // Delegate
        return fallback.check(client);
    }
}