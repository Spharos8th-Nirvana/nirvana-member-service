package com.nirvana.member.dto.event;

import java.util.UUID;

/**
 * 가입 프로필 생성 완료. Auth가 받으면 계정을 ACTIVE로 바꾼다.
 * eventType·userUuid·requestEventId는 기존 Auth 소비 계약이고, eventId는 Auth의 processedEvents 멱등 키다.
 */
public record ProfileCreated(UUID eventId, String eventType, UUID userUuid, UUID requestEventId) {
    public static final String TYPE = "ProfileCreated";

    public static ProfileCreated of(UUID userUuid, UUID requestEventId) {
        return new ProfileCreated(UUID.randomUUID(), TYPE, userUuid, requestEventId);
    }
}
