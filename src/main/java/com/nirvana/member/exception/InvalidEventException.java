package com.nirvana.member.exception;

/**
 * 받은 Kafka 메시지의 형식 오류(JSON 아님, 필수 필드 누락, 키 불일치, 모르는 schemaVersion).
 * 다시 시도해도 성공할 수 없으므로 재시도 없이 DLT로 보낸다 (Kafka 통합본 K-15).
 */
public class InvalidEventException extends RuntimeException {
    public InvalidEventException() {
        super(null, null, false, false);
    }
}
