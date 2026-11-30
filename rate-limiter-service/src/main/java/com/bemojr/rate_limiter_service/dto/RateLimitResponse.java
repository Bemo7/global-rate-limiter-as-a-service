package com.bemojr.rate_limiter_service.dto;

import lombok.Builder;

@Builder
public record RateLimitResponse(boolean allowed,
        long remaining,
        long windowSeconds,
        long max,
        long retryAfter
) {}