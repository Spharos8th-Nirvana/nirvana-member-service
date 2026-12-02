package com.nirvana.member.dto.command;

import java.util.UUID;

/** 가입 이벤트(ProfileCreationRequested)로 프로필을 만들 때 필요한 값. eventId는 중복 처리 방지와 완료 이벤트 연결에 쓴다. */
public record SignupProfileCommand(UUID eventId, UUID userUuid, String name, String countryCode) {
}
