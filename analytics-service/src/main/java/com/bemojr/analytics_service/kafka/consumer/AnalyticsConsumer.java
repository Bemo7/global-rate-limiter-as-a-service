package com.bemojr.analytics_service.kafka.consumer;

import com.bemojr.analytics_service.repository.dao.AnalyticsRepository;
import com.bemojr.analytics_service.repository.entity.AnalyticsLog;
import com.bemojr.core.event.RequestApprovedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

/**
 * Kafka consumer that persists approved rate-limit events as analytics records.
 * It bridges the event-driven architecture between the rate-limiter service and the analytics store.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsConsumer {
    private final AnalyticsRepository repository;

    /**
     * Consumes an approved request event and stores it as a durable analytics log entry.
     */
    @KafkaListener(topics = {"${app.rate-limiter.events.topic-name:rate-limiter-events}"},
            groupId = "${spring.kafka.consumer.group-id:analytics-group}")
    public void handleRequestApprovedEvent(@Payload RequestApprovedEvent event) {
        log.info("[X] Received request approved event...");
        AnalyticsLog log = AnalyticsLog.builder()
                .clientId(event.getClientId())
                .endpoint(event.getEndpoint())
                .latency(event.getLatency())
                .requestTime(event.getRequestTime())
                .build();
        repository.save(log);
    }
}
