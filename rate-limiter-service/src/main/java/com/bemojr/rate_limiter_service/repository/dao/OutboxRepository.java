package com.bemojr.rate_limiter_service.repository.dao;

import com.bemojr.rate_limiter_service.repository.entity.Outbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<Outbox, UUID> {
    @Query(value = """
            SELECT * FROM outbox
            WHERE processed = false AND event_type = :eventType
            ORDER BY created_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Outbox> lockUnprocessed(@Param("eventType") String eventType,
                                 @Param("limit") int limit);
}
