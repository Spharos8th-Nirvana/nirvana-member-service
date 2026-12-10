package com.nirvana.member.dto.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Temple이 사찰 등록·수정·상태 변경 시 보내는 TempleUpserted의 payload 중 Member가 쓰는 필드 (MEM-34~36, 통합본 7번).
 * 사찰명·status·sourceVersion 등 Booking·Community용 필드는 무시한다. eventId는 봉투 최상위에 있다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TempleUpserted(
        @NotNull UUID templeUuid,
        @NotNull UUID ownerOperatorUuid
) {
    public static final String TYPE = "TempleUpserted";
}
