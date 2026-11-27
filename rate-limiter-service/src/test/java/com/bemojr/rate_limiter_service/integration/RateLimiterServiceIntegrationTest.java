package com.bemojr.rate_limiter_service.integration;

import com.bemojr.rate_limiter_service.TestContainersConfiguration;
import com.bemojr.rate_limiter_service.dto.CreateClientRequest;
import com.bemojr.rate_limiter_service.dto.CreateClientResponse;
import com.bemojr.rate_limiter_service.dto.RateLimitRequest;
import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.kafka.producer.AnalyticsProducer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.util.Objects;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.*;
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

    // A Mockito mock of a void method is already a no-op, so no doNothing() stubbing is needed.
    // (If publish() now returns a CompletableFuture, stub it:
    //  when(producer.publish(any())).thenReturn(CompletableFuture.completedFuture(null));)
    @MockitoBean
    private AnalyticsProducer producer;

    @BeforeEach
    void cleanRedis() {
        // execute(...) acquires and releases the connection; getConnection() directly leaks it.
        // flushDb is safer than flushAll if the Redis instance is ever shared.
        redisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    // ---------- helpers ----------

    private CreateClientResponse createClient(String name, long quota, long windowSeconds) {
        ResponseEntity<CreateClientResponse> response = testRestTemplate.postForEntity(
                CLIENT_API,
                new CreateClientRequest(name, quota, windowSeconds),
                CreateClientResponse.class);

        assertEquals(HttpStatus.OK, response.getStatusCode(), () -> "Create client failed: " + response);
        assertNotNull(response.getBody());
        return response.getBody();
    }

    private CreateClientResponse createClient(long quota, long windowSeconds) {
        // Unique name so tests never collide on a unique constraint (the DB isn't cleaned between tests)
        return createClient("client-" + UUID.randomUUID(), quota, windowSeconds);
    }

    private ResponseEntity<RateLimitResponse> check(UUID clientId) {
        return testRestTemplate.postForEntity(
                RATE_LIMIT_API,
                new RateLimitRequest(clientId),
                RateLimitResponse.class);
    }

    // ---------- tests ----------

    @Test
    void shouldCreateClient() {
        CreateClientResponse body = createClient("Client A " + UUID.randomUUID(), 100L, 60L);

        assertNotNull(body.getId());
        assertTrue(body.getName().startsWith("Client A "));
        assertEquals(100L, body.getQuota());
        assertEquals(60L, body.getWindowSeconds());
    }

    @Test
    void shouldAllowRequestWithinQuota() {
        UUID clientId = createClient(5L, 60L).getId();

        ResponseEntity<RateLimitResponse> response = check(clientId);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        RateLimitResponse body = response.getBody();
        assertNotNull(body);
        assertTrue(body.isAllowed());
        assertEquals(4, body.getRemaining());
    }

    @Test
    void shouldRejectWhenQuotaExceeded() {
        UUID clientId = createClient(3L, 60L).getId();

        // Requests within quota: allowed, with remaining counting down
        for (int expectedRemaining = 2; expectedRemaining >= 0; expectedRemaining--) {
            ResponseEntity<RateLimitResponse> response = check(clientId);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isAllowed());
            assertEquals(expectedRemaining, response.getBody().getRemaining());
        }

        // One over quota
        ResponseEntity<RateLimitResponse> rejected = check(clientId);

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, rejected.getStatusCode());
        assertNotNull(rejected.getBody());
        assertFalse(rejected.getBody().isAllowed());
        assertEquals(0, rejected.getBody().getRemaining());
    }

    @Test
    void shouldResetCounterAfterWindowExpires() {
        UUID clientId = createClient(2L, 3L).getId();

        for (int i = 0; i < 2; i++) {
            ResponseEntity<RateLimitResponse> response = check(clientId);
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isAllowed(), "Request " + (i + 1) + " should be allowed");
        }

        ResponseEntity<RateLimitResponse> rejected = check(clientId);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, rejected.getStatusCode());
        assertNotNull(rejected.getBody());
        assertFalse(rejected.getBody().isAllowed());

        // Poll instead of a fixed Thread.sleep: passes as soon as the window rolls over
        Awaitility.await().atMost(Duration.ofSeconds(8))
                .pollInterval(Duration.ofMillis(250))
                .untilAsserted(() -> {
                    ResponseEntity<RateLimitResponse> again = check(clientId);
                    assertEquals(HttpStatus.OK, again.getStatusCode());
                    assertNotNull(again.getBody());
                    assertTrue(again.getBody().isAllowed());
                });
    }

    @Test
    void shouldAllowExactlyQuotaRequests() throws Exception {
        final int quota = 100;
        final int totalRequests = 1000;

        // Large window so the counter can't roll over mid-test
        UUID clientId = createClient(quota, 300L).getId();

        ExecutorService executor = Executors.newFixedThreadPool(100);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(totalRequests);
        AtomicInteger allowed = new AtomicInteger();
        AtomicInteger denied = new AtomicInteger();
        Queue<Throwable> errors = new ConcurrentLinkedQueue<>();

        try {
            for (int i = 0; i < totalRequests; i++) {
                executor.submit(() -> {
                    try {
                        startGate.await(); // release all threads together to maximise contention
                        ResponseEntity<RateLimitResponse> response = check(clientId);

                        if (response.getStatusCode().is2xxSuccessful()
                                && response.getBody() != null
                                && response.getBody().isAllowed()) {
                            allowed.incrementAndGet();
                        } else {
                            denied.incrementAndGet();
                        }
                    } catch (Throwable t) {
                        errors.add(t);
                    } finally {
                        done.countDown(); // always runs, so the test can't hang
                    }
                });
            }

            startGate.countDown();
            boolean finished = done.await(60, TimeUnit.SECONDS);

            assertTrue(finished, "Requests did not complete in time");
        } finally {
            executor.shutdownNow();
        }

        assertTrue(errors.isEmpty(), () -> "Request errors: " + errors);
        assertEquals(quota, allowed.get(), "allowed");
        assertEquals(totalRequests - quota, denied.get(), "denied");
    }
}
