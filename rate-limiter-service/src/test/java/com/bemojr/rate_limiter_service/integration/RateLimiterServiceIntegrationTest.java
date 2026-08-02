package com.bemojr.rate_limiter_service.integration;

import com.bemojr.rate_limiter_service.TestContainersConfiguration;
import com.bemojr.rate_limiter_service.dto.CreateClientRequest;
import com.bemojr.rate_limiter_service.dto.CreateClientResponse;
import com.bemojr.rate_limiter_service.dto.RateLimitRequest;
import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.kafka.producer.AnalyticsProducer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class RateLimiterServiceIntegrationTest extends TestContainersConfiguration {
    private static final String CLIENT_API = "/clients";
    private static final String RATE_LIMIT_API = "/rate-limit/check";
    @Autowired
    TestRestTemplate testRestTemplate;
    @Autowired
    RedisTemplate<String, Object> redisTemplate;

    @MockitoBean
    private AnalyticsProducer producer;

    @BeforeEach
    void cleanRedis() {
        assertNotNull(redisTemplate.getConnectionFactory());
//      clear Redis before each test
        redisTemplate.getConnectionFactory()
                .getConnection()
                .serverCommands()
                .flushAll();

        doNothing().when(producer).publish(any());
    }

    @Test
    void shouldCreateClient() {
        // Given
        CreateClientRequest request = new CreateClientRequest("Client A", 100L, 60L);

        // When
        ResponseEntity<CreateClientResponse> response =
                testRestTemplate.exchange(
                        CLIENT_API,
                        HttpMethod.POST, 
                        new HttpEntity<>(request),
                        new ParameterizedTypeReference<>() {});

        // Then
        Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
        CreateClientResponse body = response.getBody();

        assertNotNull(body);
        assertNotNull(body.getId());
        assertEquals("Client A", body.getName());
        assertEquals(100L, body.getQuota());
        assertEquals(60L, body.getWindowSeconds());
    }

    @Test
    void shouldAllowRequestWithinQuota() {
        // Given
        CreateClientRequest createClientRequest = new CreateClientRequest("Client B", 5L, 60L);
        ResponseEntity<CreateClientResponse> clientResponse = testRestTemplate.exchange(
                CLIENT_API,
                HttpMethod.POST,
                new HttpEntity<>(createClientRequest),
                new ParameterizedTypeReference<>() {});
        UUID clientId = Objects.requireNonNull(clientResponse.getBody()).getId();
        RateLimitRequest request = new RateLimitRequest(clientId);

        // When
        ResponseEntity<RateLimitResponse> response =
                testRestTemplate.postForEntity(RATE_LIMIT_API, request, RateLimitResponse.class);

        // Then
        assertEquals(HttpStatus.OK, response.getStatusCode());
        RateLimitResponse body = response.getBody();

        assertNotNull(body);
        assertTrue(body.isAllowed());
        assertEquals(4, body.getRemaining());
    }

    @Test
    void shouldRejectWhenQuotaExceeded() {
        // Given
        CreateClientRequest client = new CreateClientRequest("Client C", 3L, 60L);
        CreateClientResponse created = testRestTemplate.postForObject(CLIENT_API, client, CreateClientResponse.class);
        RateLimitRequest request = new RateLimitRequest(created.getId());

        // When
        ResponseEntity<RateLimitResponse> first = testRestTemplate.exchange(
                RATE_LIMIT_API,
                HttpMethod.POST,
                new HttpEntity<>(request),
                new ParameterizedTypeReference<>() {});
        ResponseEntity<RateLimitResponse> second = testRestTemplate.exchange(
                RATE_LIMIT_API,
                HttpMethod.POST,
                new HttpEntity<>(request),
                new ParameterizedTypeReference<>() {});
        ResponseEntity<RateLimitResponse> third = testRestTemplate.exchange(
                RATE_LIMIT_API,
                HttpMethod.POST,
                new HttpEntity<>(request),
                new ParameterizedTypeReference<>() {});
        ResponseEntity<RateLimitResponse> fourth = testRestTemplate.exchange(
                RATE_LIMIT_API,
                HttpMethod.POST,
                new HttpEntity<>(request),
                new ParameterizedTypeReference<>() {});

        // Then
        assertEquals(HttpStatus.OK, first.getStatusCode());
        assertEquals(HttpStatus.OK, second.getStatusCode());
        assertEquals(HttpStatus.OK, third.getStatusCode());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, fourth.getStatusCode());

        assertNotNull(first.getBody());
        assertNotNull(second.getBody());
        assertNotNull(third.getBody());
        assertNotNull(fourth.getBody());

        assertTrue(first.getBody().isAllowed());
        assertTrue(second.getBody().isAllowed());
        assertTrue(third.getBody().isAllowed());
        assertFalse(fourth.getBody().isAllowed());
        assertEquals(0, fourth.getBody().getRemaining());
    }

    @Test
    void shouldResetCounterAfterWindowExpires() throws Exception {
        CreateClientRequest request = new CreateClientRequest("Client D", 2L, 2L);
        ResponseEntity<CreateClientResponse> client = testRestTemplate.exchange(
                CLIENT_API,
                HttpMethod.POST,
                new HttpEntity<>(request),
                new ParameterizedTypeReference<>() {});


        assertNotNull(client.getBody());

        RateLimitRequest rateRequest = new RateLimitRequest(client.getBody().getId());

        for (int i = 0; i < 2; i++) {
            testRestTemplate.exchange(
                    RATE_LIMIT_API,
                    HttpMethod.POST,
                    new HttpEntity<>(rateRequest),
                    new ParameterizedTypeReference<>() {});
        }

        ResponseEntity<RateLimitResponse> rejected = testRestTemplate.exchange(
                RATE_LIMIT_API,
                HttpMethod.POST,
                new HttpEntity<>(rateRequest),
                new ParameterizedTypeReference<>() {});

        assertNotNull(rejected.getBody());
        assertFalse(rejected.getBody().isAllowed());

        Thread.sleep(2200);
        ResponseEntity<RateLimitResponse> allowedAgain = testRestTemplate.exchange(
                RATE_LIMIT_API,
                HttpMethod.POST,
                new HttpEntity<>(rateRequest),
                new ParameterizedTypeReference<>() {});

        assertNotNull(allowedAgain.getBody());
        assertTrue(allowedAgain.getBody().isAllowed());
    }

    @Test
    void shouldAllowExactlyQuotaRequests() throws Exception {
        CreateClientRequest createClientRequest = new CreateClientRequest("Concurrent Client", 100L, 60L);

        ResponseEntity<CreateClientResponse> createClientResponse = testRestTemplate.exchange(
                CLIENT_API,
                HttpMethod.POST,
                new HttpEntity<>(createClientRequest),
                new ParameterizedTypeReference<>() {});

        assertNotNull(createClientResponse.getBody());

        ExecutorService executor = Executors.newFixedThreadPool(100);

        CountDownLatch latch = new CountDownLatch(1000);
        AtomicInteger allowed = new AtomicInteger();

        for (int i = 0; i < 1000; i++) {
            executor.submit(() -> {
                RateLimitResponse response =
                        testRestTemplate.postForObject(
                                RATE_LIMIT_API, 
                                new RateLimitRequest(
                                        createClientResponse.getBody().getId()),
                                RateLimitResponse.class);

                if (response.isAllowed()) allowed.incrementAndGet();
                latch.countDown();
            });
        }

        latch.await();
        executor.shutdown();
        assertEquals(100, allowed.get());
    }
}
