package com.nirvana.member.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 업무 트랜잭션과 같이 커밋하고, 발행기가 Kafka로 옮기는 이벤트. */
@Entity
@Table(name = "outboxEvents")
public class OutboxEvent {
    /** 이 횟수만큼 실패하면 FAILED로 두고 자동 재시도를 멈춘다 (AUTH-19 ②). */
    public static final int MAX_ATTEMPTS = 10;
    private static final long MAX_DELAY_SECONDS = 300;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 36)
    private String eventId;

    @Column(nullable = false, updatable = false, length = 50)
    private String aggregateType;

    @Column(nullable = false, updatable = false, length = 36)
    private String aggregateUuid;

    @Column(nullable = false, updatable = false, length = 80)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(nullable = false)
    private int attemptCount;

    @Column(nullable = false)
    private LocalDateTime nextAttemptAt;

    @Column(length = 500)
    private String lastError;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime publishedAt;

    protected OutboxEvent() {
    }

    public OutboxEvent(String eventId, String aggregateType, String aggregateUuid, String eventType,
                       String payload, LocalDateTime now) {
        this.eventId = eventId;
        this.aggregateType = aggregateType;
        this.aggregateUuid = aggregateUuid;
        this.eventType = eventType;
        this.payload = payload;
        this.status = Status.PENDING;
        this.nextAttemptAt = now;
        this.createdAt = now;
    }

    public void markPublished(LocalDateTime now) {
        status = Status.PUBLISHED;
        publishedAt = now;
        lastError = null;
    }

    /** 실패를 기록하고 간격을 늘려 다시 시도하게 한다. 한도에 닿으면 FAILED로 두고 true를 돌려준다. */
    public boolean recordFailure(LocalDateTime now, String errorType) {
        attemptCount++;
        lastError = errorType;
        if (attemptCount >= MAX_ATTEMPTS) {
            status = Status.FAILED;
            return true;
        }
        nextAttemptAt = now.plusSeconds(Math.min(MAX_DELAY_SECONDS, 1L << attemptCount));
        return false;
    }

    public String getEventId() {
        return eventId;
    }

    public String getAggregateUuid() {
        return aggregateUuid;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public Status getStatus() {
        return status;
    }

    public enum Status {
        PENDING, PUBLISHED, FAILED
    }
}
