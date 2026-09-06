package com.bemojr.rate_limiter_service.service;

import com.bemojr.rate_limiter_service.dto.RateLimitResponse;
import com.bemojr.rate_limiter_service.repository.entity.Client;

import java.util.UUID;

public interface FallbackRateLimiter {
    RateLimitResponse check(Client client);
}
