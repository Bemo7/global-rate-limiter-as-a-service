package com.bemojr.analytics_service.config;

import com.bemojr.core.exception.NotRetryableException;
import com.bemojr.core.exception.RetryableException;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Configures Kafka consumers and error handling for the analytics service.
 * The setup ensures events are processed reliably and failed messages can be routed to a dead-letter topic.
 */
@Configuration
@RequiredArgsConstructor
public class KafkaConfig {
    @Value("${app.rate-limiter.events.topic-name}")
    private String rateLimitEventsTopicName;

    @Value("${app.kafka.topic-replication-factor:1}")
    private Integer topicReplicationFactor;


    @Value("${app.kafka.topic-partition:3}")
    private Integer topicPartition;

    /**
     * Creates the Kafka consumer factory using the application's Kafka properties.
     */
    @Bean
    ConsumerFactory<String, Object> consumerFactory(KafkaProperties properties) {
        return new DefaultKafkaConsumerFactory<>(properties.buildConsumerProperties());
    }

    /**
     * Builds the listener container factory with retry and dead-letter behavior for failed message processing.
     */
    @Bean
    ConcurrentKafkaListenerContainerFactory<String, Object> kafkaListenerContainerFactory(
            ConsumerFactory<String, Object> consumerFactory, KafkaTemplate<String, Object> kafkaTemplate) {

        ConcurrentKafkaListenerContainerFactory<String, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafkaTemplate),
                new FixedBackOff(5000, 3));
        errorHandler.addNotRetryableExceptions(NotRetryableException.class);
        errorHandler.addRetryableExceptions(RetryableException.class);
        factory.setCommonErrorHandler(errorHandler);

        return factory;
    }

    @Bean
    NewTopic createRateLimiterEventsTopic() {
        return TopicBuilder
                .name(rateLimitEventsTopicName)
                .partitions(topicPartition)
                .replicas(topicReplicationFactor)
                .build();
    }
}
