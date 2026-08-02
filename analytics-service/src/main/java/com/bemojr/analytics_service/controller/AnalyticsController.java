package com.bemojr.analytics_service.controller;

import com.bemojr.analytics_service.dto.AnalyticsResponse;
import com.bemojr.analytics_service.dto.TrendPoint;
import com.bemojr.analytics_service.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * REST controller that exposes analytics endpoints for clients.
 * It serves read-only requests for aggregate usage statistics and historical trend data.
 */
@RestController
@RequestMapping("/analytics")
@RequiredArgsConstructor
public class AnalyticsController {
    private final AnalyticsService service;

    /**
     * Returns aggregate usage metrics for a single client, including totals and latency averages.
     */
    @GetMapping("/client/{clientId}")
    public AnalyticsResponse usage(@PathVariable UUID clientId) {
        return service.getClientUsage(clientId);
    }

    /**
     * Returns a day-by-day trend of request activity for the requested client over the supplied number of days.
     */
    @GetMapping("/trend/{clientId}")
    public List<TrendPoint> trend(@PathVariable UUID clientId, @RequestParam(defaultValue = "10", name = "days") int days) {
        return service.getTrend(clientId, days);
    }
}
