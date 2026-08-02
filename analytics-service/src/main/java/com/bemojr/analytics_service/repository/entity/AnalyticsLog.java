package com.bemojr.analytics_service.repository.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Persistence model for a single approved request event.
 * Each record represents one request that passed the rate limiter and should be considered in analytics reporting.
 */
@Entity
@Table(name = "analytics_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalyticsLog {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID clientId;

    @Column(nullable = false)
    private String endpoint;

    @Column(nullable = false)
    private Long latency;

    @Column(nullable = false)
    private LocalDateTime requestTime;
}