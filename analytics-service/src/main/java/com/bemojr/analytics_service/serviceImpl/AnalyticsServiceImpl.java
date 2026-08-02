package com.bemojr.analytics_service.serviceImpl;

import com.bemojr.analytics_service.dto.AnalyticsResponse;
import com.bemojr.analytics_service.dto.TrendPoint;
import com.bemojr.analytics_service.repository.dao.AnalyticsRepository;
import com.bemojr.analytics_service.repository.entity.AnalyticsLog;
import com.bemojr.analytics_service.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Concrete analytics implementation that computes usage summaries from persisted request logs.
 * The service turns raw event data into business-friendly metrics for API consumers.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements AnalyticsService{
    private final AnalyticsRepository repository;

    /**
     * Builds a summary response for a client by aggregating request count, average latency, and today's activity.
     */
    public AnalyticsResponse getClientUsage(UUID clientId) {
        List<AnalyticsLog> logs = repository.findByClientId(clientId);
        long total = logs.size();
        double averageLatency =
                logs.stream()
                        .mapToLong(AnalyticsLog::getLatency)
                        .average()
                        .orElse(0);

        LocalDate today = LocalDate.now();
        long todayCount = logs.stream()
                        .filter(log ->
                                log.getRequestTime()
                                        .toLocalDate()
                                        .equals(today))
                        .count();
        return AnalyticsResponse.builder()
                .clientId(clientId)
                .totalRequests(total)
                .averageLatency(averageLatency)
                .requestsToday(todayCount)
                .build();
    }

    /**
     * Groups request logs by day and returns a historical trend series for the requested client.
     */
    public List<TrendPoint> getTrend(UUID clientId, int days) {
        LocalDateTime from = LocalDateTime.now().minusDays(days);
        List<AnalyticsLog> logs = repository.findByClientIdAndRequestTimeAfter(clientId, from);

        return logs.stream()
                .collect(Collectors.groupingBy(
                        log -> log
                                .getRequestTime()
                                .toLocalDate(),
                        Collectors.counting()
                ))
                .entrySet()
                .stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry ->
                        TrendPoint.builder()
                                .date(entry.getKey())
                                .requests(entry.getValue())
                                .build()
                )
                .toList();
    }
}
