package com.nirvana.member.dto.result;

import com.nirvana.member.domain.TempleRole;
import java.util.UUID;

public record MembershipResult(UUID operatorUuid, UUID templeUuid, TempleRole role) {
}
