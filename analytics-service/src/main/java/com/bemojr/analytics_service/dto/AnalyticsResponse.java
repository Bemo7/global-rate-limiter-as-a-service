package com.bemojr.analytics_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public class AnalyticsResponse {
    private UUID clientId;
    private long totalRequests;
    private double averageLatency;
    private long requestsToday;

}
