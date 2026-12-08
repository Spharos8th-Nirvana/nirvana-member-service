package com.nirvana.member.dto.event;

import java.util.UUID;

/**
 * 닉네임 변경 이벤트의 payload (MEM-39, 통합본 4번). Community가 받아 닉네임 사본과 작성자 표시명을 갱신한다. 레코드 키는 userUuid다.
 * sourceVersion은 변경 시각(UTC epoch 마이크로초)이며, 받은 쪽은 저장된 값보다 낮으면 무시한다.
 * 개인정보는 nickname만 넣는다.
 */
public record UserProfileUpdated(UUID userUuid, String nickname, long sourceVersion) {
    public static final String TYPE = "UserProfileUpdated";
}
