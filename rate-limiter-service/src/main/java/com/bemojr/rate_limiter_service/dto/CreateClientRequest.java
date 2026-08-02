package com.bemojr.rate_limiter_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateClientRequest {
    @NotBlank
    private String name;

    @Positive
    private Long quota;

    @Positive
    private Long windowSeconds;

}
