package com.bemojr.analytics_service.service;

import com.bemojr.analytics_service.dto.AnalyticsResponse;
import com.bemojr.analytics_service.dto.TrendPoint;

import java.util.List;
import java.util.UUID;

public interface AnalyticsService {
    AnalyticsResponse getClientUsage(UUID clientId);
    List<TrendPoint> getTrend(UUID clientId, int days);
}
