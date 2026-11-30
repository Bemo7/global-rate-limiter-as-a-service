package com.bemojr.rate_limiter_service.unit;

import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.repository.dao.ClientRepository;
import com.bemojr.rate_limiter_service.repository.entity.Client;
import com.bemojr.rate_limiter_service.serviceImpl.FallbackRateLimiterImpl;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.OngoingStubbing;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.*;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

@ExtendWith(MockitoExtension.class)
class FallbackRateLimiterImplTest {
    private MutableClock clock;
    private Cache<String, Object> cache;

    @Mock
    private ClientRepository clientRepository;

    @InjectMocks
    private FallbackRateLimiterImpl service;

    private Client client;

    @BeforeEach
    void setup() {
        client = Client.builder()
                .quota(100L)
                .windowSeconds(60L)
                .build();
        client.setId(UUID.randomUUID());
        cache = Caffeine.newBuilder()
                .expireAfterWrite(1, TimeUnit.MINUTES)
                .build();
        clock = new MutableClock(
                Instant.from(
                        OffsetDateTime.of(
                                2026,
                                1,
                                1,
                                0,
                                0,
                                0,
                                0,
                                ZoneOffset.UTC)
                )
        );
        service = new FallbackRateLimiterImpl(cache, clientRepository, clock);

        // lenient so tests that don't need it don't fail strict stubbing
        lenient().when(clientRepository.findById(client.getId()))
                .thenReturn(Optional.of(client));
    }

    private String currentKey() {
        long windowIndex = clock.millis() / 1000 / client.getWindowSeconds();
        return client.getId() + ":" + windowIndex;
    }

    @Test
    void shouldAllowFirstRequest() {
        RateLimitResponse response = service.check(client.getId());
        assertTrue(response.allowed());
        assertEquals(49, response.remaining());
    }

    @Test
    void shouldAllowWhileBelowFallbackQuota() {
        cache.put(currentKey(), 48);          // this request becomes the 49th...
        RateLimitResponse response = service.check(client.getId());
        assertTrue(response.allowed());
    }

    @Test
    void shouldRejectWhenFallbackQuotaExceeded() {
        cache.put(currentKey(), 50);          // 51st request
        RateLimitResponse response = service.check(client.getId());
        assertFalse(response.allowed());
        assertEquals(0, response.remaining());
    }

    @Test
    void shouldAlwaysAllowAtLeastOneRequest() {
        client.setQuota(1L);                  // 1 / 2 instances = 0, but min is 1
        RateLimitResponse response = service.check(client.getId());
        assertTrue(response.allowed());
    }

    @Test
    void shouldResetCounterInNewWindow() {
        cache.put(currentKey(), 50);
        assertFalse(service.check(client.getId()).allowed());

        clock.advance(Duration.ofSeconds(60));   // next window

        RateLimitResponse response = service.check(client.getId());
        assertTrue(response.allowed());
        assertEquals(49, response.remaining());
    }

    @Test
    void shouldNotResetWithinSameWindow() {
        cache.put(currentKey(), 50);
        clock.advance(Duration.ofSeconds(30));   // still the same 60s window
        assertFalse(service.check(client.getId()).allowed());
    }

    static class MutableClock extends Clock {
        private Instant now;
        MutableClock(Instant start) { this.now = start; }
        void advance(Duration d) { now = now.plus(d); }
        @Override public Instant instant() { return now; }
        @Override public long millis() { return now.toEpochMilli(); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }
}
