package com.bemojr.rate_limiter_service.dto;

import lombok.Builder;

import java.util.UUID;

@Builder
public record CreateClientResponse (
        UUID id,
        String name,
        Long quota,
        Long windowSeconds
){}
