package com.bemojr.analytics_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;

@Getter
@Builder
@AllArgsConstructor
public class TrendPoint {
    private LocalDate date;
    private long requests;
}
