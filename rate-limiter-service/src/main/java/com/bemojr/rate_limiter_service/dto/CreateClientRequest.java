package com.bemojr.rate_limiter_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Builder;

@Builder
public record CreateClientRequest (
        @NotBlank
        String name,

        @Positive
        Long quota,

        @Positive
        Long windowSeconds
){}
