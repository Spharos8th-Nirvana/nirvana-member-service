package com.nirvana.member.dto.result;

import com.nirvana.member.domain.TempleRole;

/** 권한 확인 결과. role은 요청한 사찰에 소속된 경우에만 채운다. reason은 거부일 때만 채운다. */
public record AuthorizationResult(boolean allowed, TempleRole role, DenyReason reason) {
    public static AuthorizationResult allow(TempleRole role) {
        return new AuthorizationResult(true, role, null);
    }

    public static AuthorizationResult deny(TempleRole role, DenyReason reason) {
        return new AuthorizationResult(false, role, reason);
    }

    public enum DenyReason {
        /** 어느 사찰에도 소속되지 않음 */
        NOT_MEMBER,
        /** 다른 사찰 소속 */
        OTHER_TEMPLE,
        /** OWNER 전용 작업 */
        OWNER_ONLY,
        /** 역할 권한 설정 행이 없음 (MEM-32) */
        PERMISSION_NOT_CONFIGURED,
        /** 역할에 해당 권한이 없음. TRAINEE의 쓰기 작업 포함 */
        PERMISSION_DENIED
    }
}
