package com.nirvana.member.dto.response;

import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.dto.result.StaffRoleResult;
import java.util.UUID;

/** 직원 추가(MEM-09)·역할 변경(MEM-13) 응답. */
public record StaffRoleResponse(UUID operatorUuid, UUID templeUuid, TempleRole role) {
    public static StaffRoleResponse from(StaffRoleResult staff) {
        return new StaffRoleResponse(staff.operatorUuid(), staff.templeUuid(), staff.role());
    }
}
