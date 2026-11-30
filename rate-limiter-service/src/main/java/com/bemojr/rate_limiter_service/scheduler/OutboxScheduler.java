package com.bemojr.rate_limiter_service.scheduler;

import com.bemojr.core.event.RequestApprovedEvent;
import com.bemojr.rate_limiter_service.kafka.producer.AnalyticsProducer;
import com.bemojr.rate_limiter_service.repository.dao.OutboxRepository;
import com.bemojr.rate_limiter_service.repository.entity.Outbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class OutboxScheduler {
    private static final Logger log = LoggerFactory.getLogger(OutboxScheduler.class);
    private final AnalyticsProducer analyticsProducer;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

//    @Scheduled(cron = "0 */5 * * * *")
    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.SECONDS) // Run with a 5 seconds delay between execution
    @Transactional
    public void executeBatchEventPublish() {
        List<Outbox> batch = outboxRepository.lockUnprocessed(
                RequestApprovedEvent.class.getName(), 10);

        if (batch.isEmpty()) {
            return;
        }

        int published = 0;
        for (Outbox row : batch) {
            try {
                RequestApprovedEvent event =
                        objectMapper.readValue(row.getPayload(), RequestApprovedEvent.class);
                analyticsProducer.publish(row.getId().toString(), event);   // must block until acked (see below)
                row.setProcessed(true);
                row.setProcessedAt(Instant.now());
                published++;
            } catch (Exception e) {
                log.error("Failed to publish outbox event id={}", row.getId(), e);
            }
        }

        log.info("Outbox batch done: {}/{} published", published, batch.size());
    }
}
