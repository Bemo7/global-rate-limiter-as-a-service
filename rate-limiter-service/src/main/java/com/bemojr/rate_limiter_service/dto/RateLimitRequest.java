package com.bemojr.rate_limiter_service.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import java.util.UUID;

@Builder
public record RateLimitRequest (
        @NotNull
        UUID clientId
){}