package com.nirvana.member.integration;

import com.nirvana.member.dto.command.SignupProfileCommand;
import com.nirvana.member.dto.event.ProfileCreationRequested;
import com.nirvana.member.service.UserProfileService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Auth의 가입 프로필 생성 요청을 받는다 (통합본 1번).
 * 봉투와 기존 평면 형식을 읽는다.
 */
@Component
@RequiredArgsConstructor
class ProfileCreationListener {
    private final ObjectMapper json;
    private final Validator validator;
    private final UserProfileService profiles;

    @KafkaListener(topics = "${member.profile-events.topic}",
            groupId = "${member.profile-events.group-id}")
    void receive(ConsumerRecord<String, String> record) {
        if (record.value() == null) {
            return;
        }
        var received = ReceivedEvent.read(json, record.value(), ProfileCreationRequested.TYPE, true);
        if (received == null) {
            return;
        }
        var request = received.payloadAs(json, validator, ProfileCreationRequested.class);
        ReceivedEvent.requireKey(record, request.userUuid());
        // 완료 이벤트는 프로필과 같은 트랜잭션에서 outbox에 기록되고 OutboxRelay가 보낸다.
        profiles.createFromSignup(new SignupProfileCommand(received.eventId(), request.userUuid(), request.name(),
                request.normalizedCountryCode()));
    }
}
