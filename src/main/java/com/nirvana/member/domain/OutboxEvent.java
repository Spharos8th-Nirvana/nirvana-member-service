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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 다른 서비스로 보낼 이벤트 대기열(outboxEvents). 업무 데이터와 같은 트랜잭션에 기록하고 발행기가 Kafka로 보낸다.
 * 전송에 실패하면 간격을 늘려 다시 시도하고, {@value #MAX_ATTEMPTS}번째 실패에서 FAILED로 바꾼다.
 */
@Getter
@Entity
@Table(name = "outboxEvents")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEvent {
    public static final int MAX_ATTEMPTS = 10;
    private static final long MAX_BACKOFF_SECONDS = 300;
    private static final int MAX_ERROR_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "eventId", nullable = false, updatable = false, length = 36)
    private String eventId;

    @Column(name = "aggregateType", nullable = false, updatable = false, length = 50)
    private String aggregateType;

    @Column(name = "aggregateUuid", nullable = false, updatable = false, length = 36)
    private String aggregateUuid;

    @Column(name = "eventType", nullable = false, updatable = false, length = 80)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, updatable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    @Column(name = "attemptCount", nullable = false)
    private int attemptCount;

    @Column(name = "nextAttemptAt", nullable = false)
    private LocalDateTime nextAttemptAt;

    @Column(name = "lastError", length = MAX_ERROR_LENGTH)
    private String lastError;

    @Column(name = "createdAt", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "publishedAt")
    private LocalDateTime publishedAt;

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

    /** 전송하는 동안 다른 발행기가 집어 가지 않도록 다음 시도 시각을 미룬다. 전송 중 서버가 죽으면 이 시각 뒤에 다시 시도한다. */
    public void claim(LocalDateTime until) {
        this.nextAttemptAt = until;
    }

    public void markPublished(LocalDateTime now) {
        this.status = Status.PUBLISHED;
        this.publishedAt = now;
        this.lastError = null;
    }

    /** 전송 실패를 기록한다. 2^n초(최대 300초) 뒤에 다시 시도하고, {@value #MAX_ATTEMPTS}번째 실패면 FAILED로 바꾼다. */
    public void recordFailure(LocalDateTime now, String error) {
        this.attemptCount++;
        this.lastError = truncate(error);
        if (attemptCount >= MAX_ATTEMPTS) {
            this.status = Status.FAILED;
            return;
        }
        this.nextAttemptAt = now.plusSeconds(Math.min(MAX_BACKOFF_SECONDS, 1L << attemptCount));
    }

    /** 다시 시도해도 성공할 수 없는 이벤트(알 수 없는 eventType 등)를 바로 FAILED로 바꾼다. */
    public void markFailed(String error) {
        this.status = Status.FAILED;
        this.lastError = truncate(error);
    }

    public boolean isFailed() {
        return status == Status.FAILED;
    }

    private static String truncate(String error) {
        if (error == null || error.length() <= MAX_ERROR_LENGTH) {
            return error;
        }
        return error.substring(0, MAX_ERROR_LENGTH);
    }

    public enum Status {
        PENDING, PUBLISHED, FAILED
    }
}
