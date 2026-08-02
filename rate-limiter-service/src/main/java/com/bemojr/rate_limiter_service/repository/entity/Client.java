package com.bemojr.rate_limiter_service.repository.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/**
 * Represents a client configuration that the rate limiter evaluates for each request.
 * It stores the quota, time window, and active status used for enforcement decisions.
 */
@Entity
@Table(name = "clients")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Client {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    /**
     * Maximum number of requests allowed
     * within a window.
     */
    @Column(nullable = false)
    private Long quota;

    /**
     * Window size in seconds.
     */
    @Column(nullable = false)
    private Long windowSeconds;

    @Column(nullable = false)
    private Boolean active;

}