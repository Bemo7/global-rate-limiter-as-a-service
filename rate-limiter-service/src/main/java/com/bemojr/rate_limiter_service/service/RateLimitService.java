package com.bemojr.rate_limiter_service.service;

import com.bemojr.rate_limiter_service.dto.RateLimitResponse;

import java.util.UUID;

public interface RateLimitService {
    RateLimitResponse check(UUID clientId);
}
