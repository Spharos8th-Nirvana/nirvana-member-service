package com.nirvana.member.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/** 내 프로필 수정 요청 (MEM-03). 이름은 국가별 이름 규칙(AUTH-96)으로 검증한다. */
public record MyProfileUpdateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 30) String nickname,
        @Pattern(regexp = IsoCountryCode.FORMAT) @IsoCountryCode String countryCode
) {
    public String normalizedCountryCode() {
        return countryCode == null ? null : countryCode.toUpperCase(Locale.ROOT);
    }

    @AssertTrue(message = "이름 형식을 확인해주세요.")
    public boolean isNameValid() {
        return name == null || name.isBlank() || PersonNameRule.isValid(name.strip(), countryCode);
    }
}
