package com.nirvana.member.repository;

import com.nirvana.member.domain.ProcessedEvent;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
    /**
     * eventId를 원자적으로 선점한다. 처음 받은 이벤트면 1, 이미 기록된 이벤트면 0을 돌려준다.
     * 조회 후 삽입은 동시에 두 건이 들어오면 둘 다 통과할 수 있어 PK 고유 제약에 맡긴다.
     * ON DUPLICATE KEY UPDATE는 Connector/J 기본 설정(useAffectedRows=false)에서 중복에도 1을 돌려줄 수 있어 쓰지 않는다.
     */
    @Modifying
    @Query(value = """
            insert ignore into processedEvents (eventId, eventType, processedAt)
            values (:eventId, :eventType, :processedAt)
            """, nativeQuery = true)
    int insertIfAbsent(@Param("eventId") String eventId, @Param("eventType") String eventType,
                       @Param("processedAt") LocalDateTime processedAt);
}
