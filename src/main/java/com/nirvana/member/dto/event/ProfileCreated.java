package com.nirvana.member.dto.event;

import java.util.UUID;

/**
 * 가입 프로필 생성 완료 이벤트. Auth가 받아 계정을 ACTIVE로 바꾼다.
 * 형식은 Auth 소비 계약(nirvana-auth-service#17)을 따르며, 레코드 키는 userUuid다.
 */
public record ProfileCreated(String eventType, UUID userUuid, UUID requestEventId) {
    public static final String TYPE = "ProfileCreated";

    public static ProfileCreated of(UUID userUuid, UUID requestEventId) {
        return new ProfileCreated(TYPE, userUuid, requestEventId);
    }
}
