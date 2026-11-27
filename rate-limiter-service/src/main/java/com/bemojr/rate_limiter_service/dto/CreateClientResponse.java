package com.bemojr.rate_limiter_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateClientResponse {
    private UUID id;
    private String name;
    private Long quota;
    private Long windowSeconds;
}
