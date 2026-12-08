package com.nirvana.member.dto.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Kafka 이벤트 공통 봉투 (AUTH-102, 통합본 K-01). 이벤트별 데이터는 payload에만 넣고, outboxEvents.payload에는 봉투 전체를 저장한다.
 * eventId는 outbox 행의 eventId와 같아 재발행해도 바뀌지 않는다. occurredAt은 UTC ISO-8601(끝 Z), traceparent는 분산 추적 도입 전까지 null이다.
 */
public record EventEnvelope<T>(String eventId, String eventType, int schemaVersion, String occurredAt,
                               String producer, String traceparent, T payload) {
    public static final int SCHEMA_VERSION = 1;
    public static final String PRODUCER = "member-service";

    public static <T> EventEnvelope<T> of(UUID eventId, String eventType, Instant occurredAt, T payload) {
        return new EventEnvelope<>(eventId.toString(), eventType, SCHEMA_VERSION, occurredAt.toString(), PRODUCER,
                null, payload);
    }
}
