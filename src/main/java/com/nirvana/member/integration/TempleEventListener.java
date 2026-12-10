package com.nirvana.member.integration;

import com.nirvana.member.dto.event.TempleUpserted;
import com.nirvana.member.service.TempleMembershipService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Temple의 사찰 이벤트를 받는다. TempleUpserted만 처리하고 같은 토픽의 다른 종류(TempleStatusChanged 등)는 무시한다. */
@Component
@RequiredArgsConstructor
class TempleEventListener {
    private final ObjectMapper json;
    private final Validator validator;
    private final TempleMembershipService memberships;

    @KafkaListener(topics = "${member.temple-events.topic}", groupId = "${member.temple-events.group-id}")
    void receive(ConsumerRecord<String, String> record) {
        if (record.value() == null) {
            return;
        }
        var received = ReceivedEvent.read(json, record.value(), TempleUpserted.TYPE, false);
        if (received == null) {
            return;
        }
        var event = received.payloadAs(json, validator, TempleUpserted.class);
        ReceivedEvent.requireKey(record, event.templeUuid());
        memberships.prepareTemple(received.eventId(), event.templeUuid(), event.ownerOperatorUuid());
    }
}
