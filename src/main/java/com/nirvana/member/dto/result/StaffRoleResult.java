package com.nirvana.member.dto.result;

import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import java.util.UUID;

/** 직원 추가·역할 변경 결과. 방금 저장한 소속은 createdAt(DB 기본값)을 아직 모르므로 넣지 않는다. */
public record StaffRoleResult(UUID operatorUuid, UUID templeUuid, TempleRole role) {
    public static StaffRoleResult from(TempleMember member) {
        return new StaffRoleResult(member.getOperatorUuid(), member.getTempleUuid(), member.getRole());
    }
}
