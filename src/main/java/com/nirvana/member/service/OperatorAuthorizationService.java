package com.nirvana.member.service;

import com.nirvana.member.domain.OperatorAction;
import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.dto.result.AuthorizationResult;
import com.nirvana.member.dto.result.AuthorizationResult.DenyReason;
import com.nirvana.member.dto.result.MembershipResult;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.repository.TempleMemberRepository;
import com.nirvana.member.repository.TempleRolePermissionRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 운영자의 사찰 업무 권한을 최신 소속·역할·권한으로 판단한다 (MEM-21·22·28~32). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OperatorAuthorizationService {
    private final TempleMemberRepository members;
    private final TempleRolePermissionRepository permissions;

    public AuthorizationResult check(UUID operatorUuid, UUID templeUuid, OperatorAction action) {
        TempleMember member = members.findByOperatorUuid(operatorUuid.toString()).orElse(null);
        if (member == null) {
            return AuthorizationResult.deny(null, DenyReason.NOT_MEMBER);
        }
        if (!member.belongsTo(templeUuid)) {
            return AuthorizationResult.deny(null, DenyReason.OTHER_TEMPLE);
        }
        TempleRole role = member.getRole();
        if (role == TempleRole.OWNER) {
            return AuthorizationResult.allow(role);
        }
        if (action.ownerOnly()) {
            return AuthorizationResult.deny(role, DenyReason.OWNER_ONLY);
        }
        if (role == TempleRole.TRAINEE && action.write()) {
            return AuthorizationResult.deny(role, DenyReason.PERMISSION_DENIED);
        }
        return permissions.findByTempleUuidAndRole(templeUuid.toString(), role)
                .map(setting -> setting.allows(action)
                        ? AuthorizationResult.allow(role)
                        : AuthorizationResult.deny(role, DenyReason.PERMISSION_DENIED))
                // 설정이 없으면 기본 권한을 주지 않고 거부한다 (MEM-32).
                .orElseGet(() -> AuthorizationResult.deny(role, DenyReason.PERMISSION_NOT_CONFIGURED));
    }

    public MembershipResult findMembership(UUID operatorUuid) {
        return members.findByOperatorUuid(operatorUuid.toString())
                .map(member -> new MembershipResult(member.getOperatorUuid(), member.getTempleUuid(),
                        member.getRole()))
                .orElseThrow(() -> new ProfileException(ErrorCode.MEMBERSHIP_NOT_FOUND));
    }
}
