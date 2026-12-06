package com.nirvana.member.service;

import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.dto.result.StaffResult;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.repository.TempleMemberRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 사찰 OWNER의 직원 목록·상세 조회 (MEM-07·08). 요청자가 그 사찰의 현재 OWNER가 아니면 FORBIDDEN이다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TempleStaffService {
    private final TempleMemberRepository members;

    public Page<StaffResult> list(UUID requester, UUID templeUuid, int page, int size) {
        requireOwner(requester, templeUuid);
        var pageable = PageRequest.of(page, size, Sort.by("createdAt", "id").descending());
        return members.findAllByTempleUuidAndRoleNot(templeUuid.toString(), TempleRole.OWNER, pageable)
                .map(StaffResult::from);
    }

    public StaffResult get(UUID requester, UUID templeUuid, UUID operatorUuid) {
        requireOwner(requester, templeUuid);
        return members.findByTempleUuidAndOperatorUuidAndRoleNot(
                        templeUuid.toString(), operatorUuid.toString(), TempleRole.OWNER)
                .map(StaffResult::from)
                .orElseThrow(() -> new ProfileException(ErrorCode.STAFF_NOT_FOUND));
    }

    private void requireOwner(UUID requester, UUID templeUuid) {
        members.findByOperatorUuid(requester.toString())
                .filter(member -> member.belongsTo(templeUuid) && member.getRole() == TempleRole.OWNER)
                .orElseThrow(() -> new ProfileException(ErrorCode.FORBIDDEN));
    }
}
