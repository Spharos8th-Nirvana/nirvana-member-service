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
 * 전환 기간에는 새 토픽과 옛 토픽을 함께 구독하고, 봉투와 옛 평면 형식을 모두 읽는다(payload 객체가 있으면 봉투).
 * Auth가 봉투·새 토픽으로 바꾸고 옛 토픽 lag이 0이 되면 옛 토픽 구독과 평면 형식 읽기를 지운다.
 */
@Component
@RequiredArgsConstructor
class ProfileCreationListener {
    private final ObjectMapper json;
    private final Validator validator;
    private final UserProfileService profiles;

    @KafkaListener(topics = {"${member.profile-events.topic}", "${member.profile-events.legacy-topic}"},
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
