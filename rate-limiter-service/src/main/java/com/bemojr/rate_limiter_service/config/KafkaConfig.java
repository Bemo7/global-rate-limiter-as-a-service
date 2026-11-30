package com.bemojr.rate_limiter_service.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Configures Kafka producers and topic creation for the rate-limiter service.
 * It enables event publication for approved requests.
 */
@Configuration
public class KafkaConfig {
    @Value("${app.rate-limiter.events.topic-name}")
    private String rateLimitEventsTopicName;

    @Value("${app.rate-limiter.commands.topic-name}")
    private String rateLimitCommandsTopicName;

    @Value("${app.kafka.topic-replication-factor:1}")
    private Integer topicReplicationFactor;

    @Value("${app.kafka.topic-partition:3}")
    private Integer topicPartition;

    @Bean
    NewTopic createRateLimiterEventsTopic() {
        return TopicBuilder
                .name(rateLimitEventsTopicName)
                .partitions(topicPartition)
                .replicas(topicReplicationFactor)
                .build();
    }

    @Bean
    NewTopic createRateLimiterCommandsTopic() {
        return TopicBuilder
                .name(rateLimitCommandsTopicName)
                .partitions(topicPartition)
                .replicas(topicReplicationFactor)
                .build();
    }
}
