package com.bemojr.rate_limiter_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class RateLimitResponse {
    private boolean allowed;
    private long remaining;
    private long windowSeconds;
    private long max;
    private long retryAfter;
}