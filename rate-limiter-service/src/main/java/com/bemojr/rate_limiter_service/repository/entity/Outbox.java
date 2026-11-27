package com.bemojr.rate_limiter_service.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import lombok.*;

import java.time.Instant;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Outbox extends BaseEntity{
    private String eventType;
    private String payload;
    private Instant processedAt;

    @Column(columnDefinition = "boolean default false")
    private boolean processed;
}
