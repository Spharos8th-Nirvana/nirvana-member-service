package com.nirvana.member.dto.result;

import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

public record StaffResult(UUID operatorUuid, UUID templeUuid, TempleRole role, Instant createdAt) {
    public static StaffResult from(TempleMember member) {
        return new StaffResult(member.getOperatorUuid(), member.getTempleUuid(), member.getRole(),
                member.getCreatedAt().toInstant(ZoneOffset.UTC));
    }
}
