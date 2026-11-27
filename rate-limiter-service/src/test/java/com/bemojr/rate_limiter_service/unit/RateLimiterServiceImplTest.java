package com.bemojr.rate_limiter_service.unit;

import com.bemojr.core.event.RequestApprovedEvent;
import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.kafka.producer.AnalyticsProducer;
import com.bemojr.rate_limiter_service.repository.dao.ClientRepository;
import com.bemojr.rate_limiter_service.repository.dao.OutboxRepository;
import com.bemojr.rate_limiter_service.repository.entity.Client;
import com.bemojr.rate_limiter_service.service.FallbackRateLimiter;
import com.bemojr.rate_limiter_service.service.RedisRateLimiterService;
import com.bemojr.rate_limiter_service.serviceImpl.RateLimitServiceImpl;
import com.bemojr.rate_limiter_service.serviceImpl.RedisRateLimiterServiceImpl;
import com.bemojr.rate_limiter_service.util.RedisKeyGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RateLimiterServiceImplTest {
    @Mock
    private ClientRepository clientRepository;

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private RedisScript<Long> rateLimiterScript;

    @Mock
    private RedisKeyGenerator keyGenerator;

    @Mock
    private AnalyticsProducer producer;

    @Mock
    private FallbackRateLimiter fallback;

    @Mock
    private ValueOperations<String, Object> valueOperations;
    private RateLimitServiceImpl service;

    private UUID clientId;
    private Client client;

    @BeforeEach
    void setUp() {
        clientId = UUID.randomUUID();
        client = Client.builder()
                .name("Premium")
                .quota(100L)
                .windowSeconds(60L)
                .build();
        client.setId(clientId);

        ObjectMapper objectMapper = new ObjectMapper();

        RedisRateLimiterService redisRateLimiterService = new RedisRateLimiterServiceImpl(
                redisTemplate,
                stringRedisTemplate,
                rateLimiterScript,
                keyGenerator,
                fallback,
                clientRepository,
                outboxRepository,
                objectMapper
        );
        this.service = new RateLimitServiceImpl(redisRateLimiterService);
    }

    @Test
    void shouldAllowRequestWhenWithinQuota() {
        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        when(keyGenerator.clientConfigKey(clientId))
                .thenReturn("client-config");
        when(keyGenerator.rateLimitKey(clientId))
                .thenReturn("rate-limit");
        when(valueOperations.getAndExpire(anyString(), any(Duration.class)))
                .thenReturn(client);
        when(stringRedisTemplate.execute(
                eq(rateLimiterScript),
                anyList(),
                eq("60")))
                .thenReturn(1L);
        RateLimitResponse response = service.check(clientId);
        assertTrue(response.isAllowed());
        assertEquals(99, response.getRemaining());
        assertEquals(60L, response.getWindowSeconds());
//        verify(producer).publish(any(RequestApprovedEvent.class));
    }

    @Test
    void shouldLoadClientFromRepositoryWhenCacheMissOccurs() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(keyGenerator.clientConfigKey(clientId)).thenReturn("config");

        when(keyGenerator.rateLimitKey(clientId)).thenReturn("limit");
        when(valueOperations.getAndExpire(anyString(), any(Duration.class))).thenReturn(null);

        when(clientRepository.findById(clientId)).thenReturn(Optional.of(client));
        when(stringRedisTemplate.execute(eq(rateLimiterScript), anyList(), eq("60"))).thenReturn(5L);

        service.check(clientId);
        verify(clientRepository).findById(clientId);
        verify(valueOperations).set(eq("config"), eq(client), any(Duration.class));
    }

    @Test
    void shouldNotQueryRepositoryWhenClientExistsInRedis() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(keyGenerator.clientConfigKey(clientId)).thenReturn("config");
        when(keyGenerator.rateLimitKey(clientId)).thenReturn("limit");
        when(valueOperations.getAndExpire(anyString(), any(Duration.class))).thenReturn(client);
        when(stringRedisTemplate.execute(eq(rateLimiterScript), anyList(), eq("60"))).thenReturn(10L);

        service.check(clientId);
        verify(clientRepository, never()).findById(any());
    }

    @Test
    void shouldRejectRequestWhenQuotaExceeded() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        when(keyGenerator.clientConfigKey(clientId)).thenReturn("config");
        when(keyGenerator.rateLimitKey(clientId)).thenReturn("limit");

        when(valueOperations.getAndExpire(anyString(), any(Duration.class))).thenReturn(client);
        when(stringRedisTemplate.execute(eq(rateLimiterScript), anyList(), eq("60"))).thenReturn(101L);

        RateLimitResponse response = service.check(clientId);
        assertFalse(response.isAllowed());
        assertEquals(0L, response.getRemaining());
        verify(producer, never()).publish(any());
    }

    @Test
    @Disabled
    void shouldThrowExceptionWhenRedisScriptReturnsNull() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(keyGenerator.clientConfigKey(clientId)).thenReturn("config");
        when(keyGenerator.rateLimitKey(clientId)).thenReturn("limit");
        when(valueOperations.getAndExpire(anyString(), any(Duration.class))).thenReturn(client);
        when(stringRedisTemplate.execute(eq(rateLimiterScript), anyList(), eq("60"))).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> service.check(clientId));
    }

    @Test
    void shouldThrowWhenClientDoesNotExist() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(keyGenerator.clientConfigKey(clientId)).thenReturn("config");

        when(valueOperations.getAndExpire(anyString(), any(Duration.class))).thenReturn(null);
        when(clientRepository.findById(clientId)).thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () -> service.check(clientId));
    }
}