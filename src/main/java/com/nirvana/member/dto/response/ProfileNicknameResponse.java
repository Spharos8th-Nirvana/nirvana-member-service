package com.nirvana.member.dto.response;

import java.util.UUID;

public record ProfileNicknameResponse(UUID userUuid, String nickname) {
}
