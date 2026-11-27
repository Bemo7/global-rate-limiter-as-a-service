package com.bemojr.rate_limiter_service.serviceImpl;

import com.bemojr.core.event.RequestApprovedEvent;
import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.repository.dao.ClientRepository;
import com.bemojr.rate_limiter_service.repository.dao.OutboxRepository;
import com.bemojr.rate_limiter_service.repository.entity.Client;
import com.bemojr.rate_limiter_service.repository.entity.Outbox;
import com.bemojr.rate_limiter_service.service.FallbackRateLimiter;
import com.bemojr.rate_limiter_service.service.RedisRateLimiterService;
import com.bemojr.rate_limiter_service.util.RedisKeyGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Core rate-limiting service that combines Redis-backed enforcement with event publication.
 * It loads client configuration, evaluates the request against the configured quota, and emits analytics events for approved requests.
 */
@Component
@RequiredArgsConstructor
public class RedisRateLimiterServiceImpl implements RedisRateLimiterService {
    private final RedisTemplate<String, Object> redisTemplate;      // cache
    private final StringRedisTemplate stringRedisTemplate;          // rate limiter
    private final RedisScript<Long> rateLimiterScript;
    private final RedisKeyGenerator keyGenerator;
    private final FallbackRateLimiter fallback;
    private final ClientRepository clientRepository;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final int CLIENT_CONFIG_CACHE_DURATION = 3 * 60 * 1000;
    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiterServiceImpl.class);

    /**
     * Executes the Redis Lua script that atomically increments request count for the client window.
     * If Redis becomes unavailable, the circuit breaker routes execution to the fallback implementation.
     */
    @CircuitBreaker(name="redisLimiter", fallbackMethod="fallbackCheck")
    @Transactional
    public RateLimitResponse executeRedisLimiter(UUID clientId) {
        long start = System.nanoTime();
        ValueOperations<String, Object> valueOperations = redisTemplate.opsForValue();
        String clientConfigKey = keyGenerator.clientConfigKey(clientId);
        Client client = (Client) valueOperations.getAndExpire(clientConfigKey, Duration.ofMillis(CLIENT_CONFIG_CACHE_DURATION));

        // If cached client configuration is null, fetch client configuration from the datasource
        if (Objects.isNull(client)) {
            client = clientRepository.findById(clientId).orElseThrow();
            valueOperations.set(clientConfigKey, client, Duration.ofMillis(CLIENT_CONFIG_CACHE_DURATION));
        }
        String rateLimitKey = keyGenerator.rateLimitKey(client.getId());
        Long current = stringRedisTemplate.execute(
                rateLimiterScript,
                Collections.singletonList(rateLimitKey),
                client.getWindowSeconds().toString()
        );

        boolean allowed = current <= client.getQuota();
        long remaining = Math.max(client.getQuota() - current, 0);
        long latencyNanos = System.nanoTime() - start;
        long latencyMillis = TimeUnit.NANOSECONDS.toMillis(latencyNanos);

        if (allowed) {
            RequestApprovedEvent payload = RequestApprovedEvent.builder()
                    .clientId(clientId)
                    .endpoint("/rate-limit/check")
                    .latency(latencyMillis)
                    .requestTime(LocalDateTime.now())
                    .build();
            try {
                String mappedEvent = objectMapper.writeValueAsString(payload);

                Outbox outboxEntity = Outbox.builder()
                        .payload(mappedEvent)
                        .processedAt(Instant.now())
                        .eventType(RequestApprovedEvent.class.getName())
                        .build();
                outboxRepository.save(outboxEntity);
            } catch (JsonProcessingException e) {
                // Ignore
                log.error("Failed to process store outbox entity for event type => {}", RequestApprovedEvent.class.getName());
            }
        }

        return RateLimitResponse.builder()
                .allowed(allowed)
                .remaining(remaining)
                .max(client.getQuota())
                .windowSeconds(client.getWindowSeconds())
                .retryAfter(redisTemplate.getExpire(rateLimitKey))
                .build();
    }

    /**
     * Fallback path used when Redis-based rate limiting is degraded or unavailable.
     * It preserves availability by enforcing a reduced local quota with an in-memory cache.
     */
    public RateLimitResponse fallbackCheck(UUID clientId, Exception ex) {
        // Delegate
        log.error("Exception encountered... Fallback initiated {}", ex.getLocalizedMessage());
        return fallback.check(clientId);
    }
}
