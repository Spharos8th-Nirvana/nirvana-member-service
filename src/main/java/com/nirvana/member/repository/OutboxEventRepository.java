package com.nirvana.member.repository;

import com.nirvana.member.domain.OutboxEvent;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {
    /** 보낼 시각이 된 PENDING 이벤트 1건을 잠근다. 다른 발행기가 잠근 행은 건너뛴다(SKIP LOCKED). */
    @Query(value = """
            select * from outboxEvents
            where status = 'PENDING' and nextAttemptAt <= :now
            order by nextAttemptAt, id
            limit 1 for update skip locked
            """, nativeQuery = true)
    Optional<OutboxEvent> lockNextPending(@Param("now") LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select event from OutboxEvent event
            where event.eventId = :eventId and event.status = :status and event.nextAttemptAt = :claimedUntil
            """)
    Optional<OutboxEvent> lockClaim(@Param("eventId") String eventId,
                                    @Param("status") OutboxEvent.Status status,
                                    @Param("claimedUntil") LocalDateTime claimedUntil);

    boolean existsByAggregateUuidAndEventTypeAndStatus(String aggregateUuid, String eventType,
                                                       OutboxEvent.Status status);
}
