package com.bemojr.rate_limiter_service.unit;

import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.repository.entity.Client;
import com.bemojr.rate_limiter_service.serviceImpl.FallbackRateLimiterImpl;
import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;

@ExtendWith(MockitoExtension.class)
class FallbackRateLimiterImplTest {
    @Mock
    private Cache<String, Integer> cache;

    @InjectMocks
    private FallbackRateLimiterImpl service;

    private Client client;

    @BeforeEach
    void setup() {
        client = Client.builder()
                .id(UUID.randomUUID())
                .quota(100L)
                .windowSeconds(60L)
                .build();

        service = new FallbackRateLimiterImpl(cache);
    }

    @Test
    void shouldAllowFirstRequest() {
        when(cache.getIfPresent(anyString())).thenReturn(null);

        RateLimitResponse response = service.check(client);
        assertTrue(response.isAllowed());
        assertEquals(49, response.getRemaining());

        verify(cache).put(anyString(), eq(1));
    }

    @Test
    void shouldAllowWhileBelowFallbackQuota() {
        when(cache.getIfPresent(anyString())).thenReturn(10);
        RateLimitResponse response = service.check(client);
        assertTrue(response.isAllowed());
    }

//    Reject after fallback quota
    @Test
    void shouldRejectWhenFallbackQuotaExceeded() {
        when(cache.getIfPresent(anyString())).thenReturn(50);
        RateLimitResponse response = service.check(client);
        assertFalse(response.isAllowed());
        assertEquals(0, response.getRemaining());
    }

    @Test
    void shouldAlwaysAllowAtLeastOneRequest() {
        client.setQuota(1L);
        when(cache.getIfPresent(anyString())).thenReturn(null);
        RateLimitResponse response = service.check(client);
        assertTrue(response.isAllowed());
    }
}
