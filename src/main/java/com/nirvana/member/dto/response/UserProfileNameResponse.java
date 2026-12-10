package com.nirvana.member.dto.response;

import java.util.UUID;

public record UserProfileNameResponse(UUID userUuid, String name) {
}
