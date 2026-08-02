package com.bemojr.analytics_service.repository.dao;

import com.bemojr.analytics_service.repository.entity.AnalyticsLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface AnalyticsRepository extends JpaRepository<AnalyticsLog, UUID> {
    List<AnalyticsLog> findByClientId(UUID clientId);
    long countByClientId(UUID clientId);
    List<AnalyticsLog> findByClientIdAndRequestTimeAfter(UUID clientId, LocalDateTime date);
}
