package com.nirvana.member.dto.response;

import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.dto.result.MembershipResult;
import java.util.UUID;

public record MembershipResponse(UUID operatorUuid, UUID templeUuid, TempleRole role) {
    public static MembershipResponse from(MembershipResult result) {
        return new MembershipResponse(result.operatorUuid(), result.templeUuid(), result.role());
    }
}
