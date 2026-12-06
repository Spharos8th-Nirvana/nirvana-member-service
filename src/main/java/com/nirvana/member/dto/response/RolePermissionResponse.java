package com.nirvana.member.dto.response;

import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.domain.TempleRolePermission;
import java.util.LinkedHashMap;
import java.util.Map;

/** 역할 하나의 권한. permissions는 권한 컬럼 이름 → 허용 여부이며 19개 모두 담는다. */
public record RolePermissionResponse(TempleRole role, Map<String, Boolean> permissions) {
    public static RolePermissionResponse from(TempleRolePermission setting) {
        Map<String, Boolean> permissions = new LinkedHashMap<>();
        setting.permissions().forEach((action, allowed) -> permissions.put(action.code(), allowed));
        return new RolePermissionResponse(setting.getRole(), permissions);
    }
}
