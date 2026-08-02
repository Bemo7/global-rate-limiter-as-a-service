package com.bemojr.core.event;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RequestApprovedEvent {
    private UUID clientId;
    private String endpoint;
    /**
     * Processing latency in milliseconds.
     */
    private Long latency;
    private LocalDateTime requestTime;
}
