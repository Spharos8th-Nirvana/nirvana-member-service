package com.nirvana.member.dto.event;

import java.util.UUID;

/**
 * 가입 프로필 생성 완료 이벤트의 payload (통합본 2번). Auth가 받아 계정을 ACTIVE로 바꾼다. 레코드 키는 userUuid다.
 * requestEventId는 원래 ProfileCreationRequested의 eventId다. 봉투의 eventId는 Auth가 processedEvents 멱등 키로 쓴다.
 */
public record ProfileCreated(UUID userUuid, UUID requestEventId) {
    public static final String TYPE = "ProfileCreated";
}
