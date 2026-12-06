package com.nirvana.member.service;

import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.repository.TempleMemberRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** OWNER 전용 기능의 요청자 확인 (MEM-22·31). 그 사찰의 현재 OWNER가 아니면 FORBIDDEN이다. */
@Component
@RequiredArgsConstructor
class TempleOwnership {
    private final TempleMemberRepository members;

    void requireOwner(UUID requester, UUID templeUuid) {
        members.findByOperatorUuid(requester.toString())
                .filter(member -> member.belongsTo(templeUuid) && member.getRole() == TempleRole.OWNER)
                .orElseThrow(() -> new ProfileException(ErrorCode.FORBIDDEN));
    }
}
