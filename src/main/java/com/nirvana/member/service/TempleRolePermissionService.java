package com.nirvana.member.service;

import com.nirvana.member.domain.OperatorAction;
import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.domain.TempleRolePermission;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.repository.TempleRolePermissionRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사찰 OWNER의 역할별 권한 조회·수정 (MEM-25~27). 권한 확인은 매번 DB를 읽으므로 바꾼 값은 다음 요청부터 적용된다 (MEM-30).
 * 권한 행이 없으면 임의로 만들지 않는다 (MEM-32): 조회에서는 빠지고 수정은 ROLE_PERMISSION_NOT_FOUND다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TempleRolePermissionService {
    private final TempleRolePermissionRepository permissions;
    private final TempleOwnership ownership;

    public List<TempleRolePermission> list(UUID requester, UUID templeUuid) {
        ownership.requireOwner(requester, templeUuid);
        return permissions.findAllByTempleUuid(templeUuid.toString()).stream()
                .sorted(Comparator.comparing(TempleRolePermission::getRole))
                .toList();
    }

    /** role은 MANAGER·STAFF만 받는다. TRAINEE는 조회 전용으로 고정이고 OWNER는 권한 행이 없다 (MEM-26·31). */
    @Transactional
    public TempleRolePermission update(UUID requester, UUID templeUuid, String role,
                                       Map<OperatorAction, Boolean> changes) {
        ownership.requireOwner(requester, templeUuid);
        TempleRole target = editableRole(role);
        TempleRolePermission setting = permissions.lockByTempleUuidAndRole(templeUuid.toString(), target)
                .orElseThrow(() -> new ProfileException(ErrorCode.ROLE_PERMISSION_NOT_FOUND));
        setting.change(changes);
        return setting;
    }

    private static TempleRole editableRole(String role) {
        if (TempleRole.MANAGER.name().equals(role)) {
            return TempleRole.MANAGER;
        }
        if (TempleRole.STAFF.name().equals(role)) {
            return TempleRole.STAFF;
        }
        throw new ProfileException(ErrorCode.VALIDATION_FAILED);
    }
}
