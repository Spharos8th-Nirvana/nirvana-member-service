package com.nirvana.member.dto.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.nirvana.member.dto.request.IsoCountryCode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.UUID;

/**
 * Auth가 가입 시 보내는 ProfileCreationRequested의 payload (통합본 1번). eventId는 봉투 최상위에 있다.
 * 전환 기간에 받는 옛 평면 형식은 메시지 전체를 이 형식으로 읽는다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProfileCreationRequested(
        @NotNull UUID userUuid,
        @NotBlank @Size(max = 100) String name,
        @Pattern(regexp = IsoCountryCode.FORMAT) @IsoCountryCode String countryCode
) {
    public static final String TYPE = "ProfileCreationRequested";

    public String normalizedCountryCode() {
        return countryCode == null ? null : countryCode.toUpperCase(Locale.ROOT);
    }
}
