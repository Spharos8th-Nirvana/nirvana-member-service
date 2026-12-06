package com.nirvana.member.integration;

import com.nirvana.member.dto.event.TempleUpserted;
import com.nirvana.member.service.TempleMembershipService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Temple의 사찰 이벤트를 받는다. TempleUpserted만 처리하고 다른 종류는 무시한다. */
@Component
@RequiredArgsConstructor
class TempleEventListener {
    private final ObjectMapper json;
    private final Validator validator;
    private final TempleMembershipService memberships;

    @KafkaListener(topics = "${member.temple-events.topic}", groupId = "${member.temple-events.group-id}")
    void receive(ConsumerRecord<String, String> record) {
        TempleUpserted event;
        try {
            if (record.value() == null) {
                return;
            }
            var payload = json.readTree(record.value());
            if (payload == null || !payload.isObject() || !payload.path("eventType").isString()) {
                throw new InvalidTempleEvent();
            }
            if (!TempleUpserted.TYPE.equals(payload.path("eventType").stringValue())) {
                return;
            }
            event = json.treeToValue(payload, TempleUpserted.class);
        } catch (JacksonException exception) {
            throw new InvalidTempleEvent();
        }
        if (!validator.validate(event).isEmpty()) {
            throw new InvalidTempleEvent();
        }
        memberships.prepareTemple(event.eventId(), event.templeUuid(), event.ownerOperatorUuid());
    }

    static class InvalidTempleEvent extends RuntimeException {
    }
}
