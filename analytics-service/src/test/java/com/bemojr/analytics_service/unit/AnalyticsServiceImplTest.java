package com.bemojr.analytics_service.unit;

import com.bemojr.analytics_service.dto.AnalyticsResponse;
import com.bemojr.analytics_service.dto.TrendPoint;
import com.bemojr.analytics_service.repository.dao.AnalyticsRepository;
import com.bemojr.analytics_service.repository.entity.AnalyticsLog;
import com.bemojr.analytics_service.serviceImpl.AnalyticsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceImplTest {

    @Mock
    private AnalyticsRepository repository;

    @InjectMocks
    private AnalyticsServiceImpl service;

    private UUID clientId;

    @BeforeEach
    void setUp() {
        clientId = UUID.randomUUID();
    }

    @Test
    void shouldReturnClientUsageStatistics() {
        LocalDateTime now = LocalDateTime.now();
        List<AnalyticsLog> logs = List.of(
                AnalyticsLog.builder()
                        .clientId(clientId)
                        .latency(100L)
                        .requestTime(now)
                        .build(),

                AnalyticsLog.builder()
                        .clientId(clientId)
                        .latency(200L)
                        .requestTime(now)
                        .build(),

                AnalyticsLog.builder()
                        .clientId(clientId)
                        .latency(300L)
                        .requestTime(now.minusDays(1))
                        .build()
        );

        when(repository.findByClientId(clientId)).thenReturn(logs);
        AnalyticsResponse response = service.getClientUsage(clientId);

        assertEquals(clientId, response.getClientId());
        assertEquals(3, response.getTotalRequests());
        assertEquals(200.0, response.getAverageLatency());
        assertEquals(2, response.getRequestsToday());

        verify(repository).findByClientId(clientId);
    }

    @Test
    void shouldReturnZeroStatisticsWhenClientHasNoRequests() {
        when(repository.findByClientId(clientId)).thenReturn(List.of());
        AnalyticsResponse response = service.getClientUsage(clientId);

        assertEquals(clientId, response.getClientId());
        assertEquals(0, response.getTotalRequests());
        assertEquals(0.0, response.getAverageLatency());
        assertEquals(0, response.getRequestsToday());
    }

    @Test
    void shouldReturnDailyTrendOrderedByDate() {
        LocalDateTime now = LocalDateTime.now();
        List<AnalyticsLog> logs = List.of(
                AnalyticsLog.builder()
                        .clientId(clientId)
                        .latency(50L)
                        .requestTime(now.minusDays(2))
                        .build(),

                AnalyticsLog.builder()
                        .clientId(clientId)
                        .latency(70L)
                        .requestTime(now.minusDays(2))
                        .build(),

                AnalyticsLog.builder()
                        .clientId(clientId)
                        .latency(80L)
                        .requestTime(now.minusDays(1))
                        .build(),

                AnalyticsLog.builder()
                        .clientId(clientId)
                        .latency(90L)
                        .requestTime(now.minusDays(1))
                        .build(),

                AnalyticsLog.builder()
                        .clientId(clientId)
                        .latency(100L)
                        .requestTime(now.minusDays(1))
                        .build()
        );

        when(repository.findByClientIdAndRequestTimeAfter(
                eq(clientId),
                any(LocalDateTime.class)))
                .thenReturn(logs);

        List<TrendPoint> trend = service.getTrend(clientId, 7);
        assertEquals(2, trend.size());

        assertEquals(
                LocalDate.now().minusDays(2),
                trend.get(0).getDate());

        assertEquals(2L, trend.get(0).getRequests());

        assertEquals(
                LocalDate.now().minusDays(1),
                trend.get(1).getDate());

        assertEquals(3L, trend.get(1).getRequests());
    }

    @Test
    void shouldReturnEmptyTrendWhenNoDataExists() {
        when(repository.findByClientIdAndRequestTimeAfter(
                eq(clientId),
                any(LocalDateTime.class)))
                .thenReturn(List.of());

        List<TrendPoint> trend = service.getTrend(clientId, 30);
        assertTrue(trend.isEmpty());
    }
}