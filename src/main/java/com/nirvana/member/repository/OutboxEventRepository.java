package com.nirvana.member.repository;

import com.nirvana.member.domain.OutboxEvent;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {
    boolean existsByAggregateUuidAndEventTypeAndStatus(String aggregateUuid, String eventType,
                                                      OutboxEvent.Status status);

    /** 발행할 차례가 된 PENDING 한 건을 잠근다. 여러 인스턴스가 같은 행을 집지 않는다. */
    @Query(value = """
            select * from outboxEvents
            where status = 'PENDING' and eventType = :eventType and nextAttemptAt <= :now
            order by nextAttemptAt, id
            limit 1 for update skip locked
            """, nativeQuery = true)
    Optional<OutboxEvent> lockNextPending(@Param("eventType") String eventType, @Param("now") LocalDateTime now);
}
