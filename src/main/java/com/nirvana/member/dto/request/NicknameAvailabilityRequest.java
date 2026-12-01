package com.nirvana.member.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NicknameAvailabilityRequest(@NotBlank @Size(max = 30) String nickname) {
}
