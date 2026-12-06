package com.nirvana.member.dto.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Temple이 사찰 등록·수정 시 보내는 이벤트 중 Member가 쓰는 필드 (MEM-34~36).
 * ownerOperatorUuid는 명세의 제안 필드명이다. 사찰 이름 등 나머지 필드는 무시한다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TempleUpserted(
        @NotNull UUID eventId,
        @NotNull UUID templeUuid,
        @NotNull UUID ownerOperatorUuid
) {
    public static final String TYPE = "TempleUpserted";
}
