package com.bemojr.rate_limiter_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public class CreateClientResponse {
    private UUID id;
    private String name;
    private Long quota;
    private Long windowSeconds;
}
