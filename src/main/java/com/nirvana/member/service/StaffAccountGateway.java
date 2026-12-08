package com.nirvana.member.service;

import java.util.UUID;

/** Auth의 직원 운영자 계정 내부 API (AUTH-65~69). 소속은 Member가, 로그인 계정은 Auth가 가진다. */
public interface StaffAccountGateway {
    /**
     * 직원 운영자 계정을 만든다. 같은 멱등 키로 다시 부르면 처음 만든 계정을 돌려준다.
     *
     * @return 만든(또는 이미 만든) 계정의 operatorUuid
     * @throws com.nirvana.member.exception.ProfileException VALIDATION_FAILED, EMAIL_ALREADY_USED,
     *         IDEMPOTENCY_CONFLICT는 Auth 응답 그대로, 그 밖의 실패는 SERVICE_UNAVAILABLE
     */
    UUID create(String idempotencyKey, String email, String password, String name);

    /**
     * 직원 운영자 계정을 지우고 세션을 끊는다. 이미 없는 계정(Auth 404 OPERATOR_NOT_FOUND)은 삭제 완료로 본다.
     *
     * @throws com.nirvana.member.exception.ProfileException 그 밖의 실패는 SERVICE_UNAVAILABLE
     */
    void delete(UUID operatorUuid);
}
