package com.nirvana.member.integration;

import com.nirvana.member.exception.InvalidEventException;
import jakarta.validation.Validator;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 받은 Kafka 메시지의 eventId와 이벤트별 데이터(payload).
 * 메시지는 공통 봉투 {eventId, eventType, schemaVersion, occurredAt, producer, traceparent, payload}다 (K-01).
 * eventId는 봉투 최상위에서, 이벤트별 필드는 payload 안에서 읽는다.
 */
record ReceivedEvent(UUID eventId, JsonNode payload) {
    static final int SUPPORTED_SCHEMA_VERSION = 1;

    /**
     * eventType이 다르면 null을 돌려준다(무시하고 커밋). 형식 오류면 {@link InvalidEventException}이다.
     * legacyFlatAllowed가 true면 payload 객체가 없는 옛 평면 형식도 받아 메시지 전체를 payload로 본다(전환 기간용).
     */
    static ReceivedEvent read(ObjectMapper json, String value, String eventType, boolean legacyFlatAllowed) {
        JsonNode message;
        try {
            message = json.readTree(value);
        } catch (JacksonException exception) {
            throw new InvalidEventException();
        }
        if (message == null || !message.isObject() || !message.path("eventType").isString()) {
            throw new InvalidEventException();
        }
        if (!eventType.equals(message.path("eventType").stringValue())) {
            return null;
        }
        UUID eventId = uuid(message.path("eventId"));
        if (!message.has("payload") && legacyFlatAllowed) {
            return new ReceivedEvent(eventId, message);
        }
        JsonNode payload = message.path("payload");
        JsonNode schemaVersion = message.path("schemaVersion");
        if (!payload.isObject() || !schemaVersion.isIntegralNumber()
                || schemaVersion.asLong() != SUPPORTED_SCHEMA_VERSION) {
            throw new InvalidEventException();
        }
        return new ReceivedEvent(eventId, payload);
    }

    /** payload를 type으로 바꾸고 검증한다. 모르는 필드는 무시한다(K-19). */
    <T> T payloadAs(ObjectMapper json, Validator validator, Class<T> type) {
        T value;
        try {
            value = json.treeToValue(payload, type);
        } catch (JacksonException exception) {
            throw new InvalidEventException();
        }
        if (value == null || !validator.validate(value).isEmpty()) {
            throw new InvalidEventException();
        }
        return value;
    }

    /** 레코드 키는 이벤트 대상 UUID 문자열이다. payload의 대상과 다르면 형식 오류다 (K-09). */
    static void requireKey(ConsumerRecord<String, String> record, UUID target) {
        if (!target.toString().equals(record.key())) {
            throw new InvalidEventException();
        }
    }

    private static UUID uuid(JsonNode node) {
        if (!node.isString()) {
            throw new InvalidEventException();
        }
        try {
            return UUID.fromString(node.stringValue());
        } catch (IllegalArgumentException exception) {
            throw new InvalidEventException();
        }
    }
}
