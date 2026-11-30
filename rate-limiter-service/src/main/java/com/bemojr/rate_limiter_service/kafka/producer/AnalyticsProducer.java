package com.bemojr.rate_limiter_service.kafka.producer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Publishes approved request events to Kafka so analytics consumers can persist usage data.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsProducer {
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.rate-limiter.events.topic-name}")
    private String rateLimitEventsTopicName;

    public void publish(String key, Object event) throws ExecutionException, InterruptedException, TimeoutException {
//        kafkaTemplate.executeInTransaction((operations) -> {
//            log.info("[X] Publishing request approved event...");
//            return operations.send(
//                    rateLimitEventsTopicName,
//                    event);
//        });
        kafkaTemplate.send(rateLimitEventsTopicName, key, event).get(5, TimeUnit.SECONDS);
    }
}