package com.nirvana.member.service;

import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.domain.TempleRolePermission;
import com.nirvana.member.dto.event.TempleUpserted;
import com.nirvana.member.repository.ProcessedEventRepository;
import com.nirvana.member.repository.TempleMemberRepository;
import com.nirvana.member.repository.TempleRolePermissionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 사찰 등록 이벤트로 OWNER 소속과 역할별 기본 권한을 준비한다 (MEM-23·24·34~36). */
@Slf4j
@Service
@RequiredArgsConstructor
public class TempleMembershipService {
    private static final List<TempleRole> PERMISSION_ROLES =
            List.of(TempleRole.MANAGER, TempleRole.STAFF, TempleRole.TRAINEE);

    private final ProcessedEventRepository processedEvents;
    private final TempleMemberRepository members;
    private final TempleRolePermissionRepository permissions;
    private final Clock clock;

    /**
     * 처리 기록, OWNER 소속, 역할별 권한을 한 트랜잭션에서 저장한다. 같은 eventId는 무시한다.
     * 이미 있는 행은 바꾸지 않고 빠진 행만 만들어, 같은 사찰 이벤트가 다시 와도 OWNER가 바꾼 권한 값을 보존한다.
     * 저장에 실패하면 전체가 롤백되고 Kafka가 같은 레코드를 다시 전달한다.
     */
    @Transactional
    public void prepareTemple(UUID eventId, UUID templeUuid, UUID ownerOperatorUuid) {
        if (processedEvents.insertIfAbsent(eventId.toString(), TempleUpserted.TYPE, LocalDateTime.now(clock)) == 0) {
            return;
        }
        registerOwner(eventId, templeUuid, ownerOperatorUuid);
        PERMISSION_ROLES.stream()
                .filter(role -> !permissions.existsByTempleUuidAndRole(templeUuid.toString(), role))
                .forEach(role -> permissions.save(TempleRolePermission.defaults(templeUuid, role)));
    }

    // OWNER 변경은 이번 범위가 아니므로(MEM-13) 기존 소속과 어긋나면 바꾸지 않고 ERROR 로그만 남긴다.
    private void registerOwner(UUID eventId, UUID templeUuid, UUID ownerOperatorUuid) {
        var existing = members.findByOperatorUuid(ownerOperatorUuid.toString());
        if (existing.isPresent()) {
            TempleMember member = existing.get();
            if (!member.belongsTo(templeUuid) || member.getRole() != TempleRole.OWNER) {
                log.error("사찰 OWNER 소속을 만들지 못함: 운영자가 이미 다른 소속·역할을 가짐(MEM-12). "
                                + "eventId={} templeUuid={} operatorUuid={} currentTempleUuid={} currentRole={}",
                        eventId, templeUuid, ownerOperatorUuid, member.getTempleUuid(), member.getRole());
            }
            return;
        }
        if (members.existsByTempleUuidAndRole(templeUuid.toString(), TempleRole.OWNER)) {
            log.error("사찰 OWNER 소속을 만들지 못함: 사찰에 다른 OWNER가 있음(MEM-20). "
                    + "eventId={} templeUuid={} operatorUuid={}", eventId, templeUuid, ownerOperatorUuid);
            return;
        }
        members.save(new TempleMember(ownerOperatorUuid, templeUuid, TempleRole.OWNER));
    }
}
