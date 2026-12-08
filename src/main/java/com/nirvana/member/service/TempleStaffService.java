package com.nirvana.member.service;

import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.dto.result.StaffResult;
import com.nirvana.member.dto.result.StaffRoleResult;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.repository.TempleMemberRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 사찰 OWNER의 직원 관리 (MEM-07~18). 요청자가 그 사찰의 현재 OWNER가 아니면 FORBIDDEN이다.
 * OWNER 본인은 관리 대상이 아니므로 조회·역할 변경·소속 해제 대상에서 뺀다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class TempleStaffService {
    /** 화면이 보내는 Idempotency-Key 최대 길이. Auth에는 사찰과 묶은 해시(64자)로 바꿔 보낸다. */
    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

    private final TempleMemberRepository members;
    private final TempleOwnership ownership;
    private final StaffAccountGateway accounts;
    private final TransactionTemplate transactions;

    public TempleStaffService(TempleMemberRepository members, TempleOwnership ownership,
                              StaffAccountGateway accounts, PlatformTransactionManager transactionManager) {
        this.members = members;
        this.ownership = ownership;
        this.accounts = accounts;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setTimeout(10);
    }

    public Page<StaffResult> list(UUID requester, UUID templeUuid, int page, int size) {
        ownership.requireOwner(requester, templeUuid);
        var pageable = PageRequest.of(page, size, Sort.by("createdAt", "id").descending());
        return members.findAllByTempleUuidAndRoleNot(templeUuid.toString(), TempleRole.OWNER, pageable)
                .map(StaffResult::from);
    }

    public StaffResult get(UUID requester, UUID templeUuid, UUID operatorUuid) {
        ownership.requireOwner(requester, templeUuid);
        return StaffResult.from(findStaff(templeUuid, operatorUuid));
    }

    /**
     * Auth에 직원 계정을 만들고 TRAINEE 소속을 등록한다 (MEM-09~12·17). 직원 이름은 Auth 운영자 계정에 저장한다.
     * 같은 Idempotency-Key로 다시 오면 Auth가 처음 만든 계정을 돌려주고, 이미 등록한 소속을 그대로 응답한다.
     * 소속 저장이 실패하면 방금 만든 Auth 계정을 지워 계정만 남지 않게 한다.
     *
     * @param idempotencyKey 화면이 보낸 키. 없으면 이번 요청에만 쓰는 키를 만든다(재시도 중복 방지 없음)
     * @throws ProfileException FORBIDDEN, VALIDATION_FAILED, EMAIL_ALREADY_USED, STAFF_ALREADY_ASSIGNED,
     *                          IDEMPOTENCY_CONFLICT, SERVICE_UNAVAILABLE
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public StaffRoleResult create(UUID requester, UUID templeUuid, String idempotencyKey, String email, String password,
                                  String name) {
        ownership.requireOwner(requester, templeUuid);
        UUID operatorUuid = accounts.create(authIdempotencyKey(templeUuid, idempotencyKey), email, password, name);
        try {
            return transactions.execute(status -> StaffRoleResult.from(assignTrainee(templeUuid, operatorUuid)));
        } catch (ProfileException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.error("직원 소속 저장 실패, Auth 계정을 되돌림(MEM-17). templeUuid={} operatorUuid={}",
                    templeUuid, operatorUuid, exception);
            compensate(operatorUuid);
            throw exception;
        }
    }

    /**
     * 직원 역할을 MANAGER·STAFF·TRAINEE 중 하나로 바꾼다 (MEM-13). OWNER 지정은 VALIDATION_FAILED다.
     *
     * @throws ProfileException VALIDATION_FAILED, FORBIDDEN, STAFF_NOT_FOUND
     */
    @Transactional
    public StaffRoleResult changeRole(UUID requester, UUID templeUuid, UUID operatorUuid, TempleRole role) {
        if (role == TempleRole.OWNER) {
            throw new ProfileException(ErrorCode.VALIDATION_FAILED);
        }
        ownership.requireOwner(requester, templeUuid);
        TempleMember staff = findStaff(templeUuid, operatorUuid);
        staff.changeRole(role);
        members.save(staff);
        log.info("Staff role changed. templeUuid={} operatorUuid={} role={}", templeUuid, operatorUuid, role);
        return StaffRoleResult.from(staff);
    }

    /**
     * 직원의 Auth 계정을 지운 뒤 소속을 지운다 (MEM-14~18). Auth를 먼저 지워 세션을 끊고,
     * 소속 삭제가 실패해도 다시 요청하면 Auth는 이미 없는 계정을 삭제 완료로 응답해 이어서 처리된다.
     * 다른 서비스의 업무 기록에 남은 operatorUuid는 건드리지 않는다.
     *
     * @throws ProfileException FORBIDDEN, STAFF_NOT_FOUND, SERVICE_UNAVAILABLE
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void remove(UUID requester, UUID templeUuid, UUID operatorUuid) {
        ownership.requireOwner(requester, templeUuid);
        TempleMember staff = findStaff(templeUuid, operatorUuid);
        accounts.delete(operatorUuid);
        transactions.executeWithoutResult(status -> members.delete(staff));
        log.info("Staff removed. templeUuid={} operatorUuid={}", templeUuid, operatorUuid);
    }

    private TempleMember assignTrainee(UUID templeUuid, UUID operatorUuid) {
        var existing = members.findByOperatorUuid(operatorUuid.toString());
        if (existing.isPresent()) {
            return requireSameTempleStaff(existing.get(), templeUuid);
        }
        try {
            return members.saveAndFlush(new TempleMember(operatorUuid, templeUuid, TempleRole.TRAINEE));
        } catch (DataIntegrityViolationException exception) {
            // 같은 계정의 소속이 동시에 저장됐다(같은 키 재시도). 이미 저장된 소속으로 판단한다.
            return members.findByOperatorUuid(operatorUuid.toString())
                    .map(member -> requireSameTempleStaff(member, templeUuid))
                    .orElseThrow(() -> exception);
        }
    }

    private static TempleMember requireSameTempleStaff(TempleMember member, UUID templeUuid) {
        if (!member.belongsTo(templeUuid) || member.getRole() == TempleRole.OWNER) {
            throw new ProfileException(ErrorCode.STAFF_ALREADY_ASSIGNED);
        }
        return member;
    }

    private void compensate(UUID operatorUuid) {
        try {
            accounts.delete(operatorUuid);
        } catch (RuntimeException failure) {
            log.error("직원 Auth 계정 되돌리기 실패. 수동 정리 필요(MEM-17). operatorUuid={}", operatorUuid, failure);
        }
    }

    private TempleMember findStaff(UUID templeUuid, UUID operatorUuid) {
        return members.findByTempleUuidAndOperatorUuidAndRoleNot(
                        templeUuid.toString(), operatorUuid.toString(), TempleRole.OWNER)
                .orElseThrow(() -> new ProfileException(ErrorCode.STAFF_NOT_FOUND));
    }

    // 다른 사찰이 같은 키를 보내도 겹치지 않게 사찰과 묶고, Auth 길이 제한(100자) 안에 들도록 해시한다.
    private static String authIdempotencyKey(UUID templeUuid, String idempotencyKey) {
        String key = idempotencyKey == null || idempotencyKey.isBlank()
                ? UUID.randomUUID().toString() : idempotencyKey.strip();
        if (key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new ProfileException(ErrorCode.VALIDATION_FAILED);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((templeUuid + ":" + key).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
