package com.nirvana.member.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nirvana.member.domain.OperatorAction;
import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.domain.TempleRolePermission;
import com.nirvana.member.exception.InvalidEventException;
import com.nirvana.member.repository.ProcessedEventRepository;
import com.nirvana.member.repository.TempleMemberRepository;
import com.nirvana.member.repository.TempleRolePermissionRepository;
import com.nirvana.member.service.TempleMembershipService;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class TempleEventListenerTest {
    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 6, 1, 0);
    private static final String EVENT_ID = "0b6f3c55-5d4f-4f43-9d8a-6a0c1b2e7f11";
    private static final UUID TEMPLE = UUID.fromString("61373043-9d01-4d6b-82e7-f2e460af20fe");
    private static final UUID OTHER_TEMPLE = UUID.fromString("3a55512b-2cfd-4d5e-afb1-2760581d6b7f");
    private static final UUID OWNER = UUID.fromString("5f0c7d2e-8a51-4c3e-9d0b-2a6f1e4b7c90");
    private static final String EVENT = """
            {"eventId":"0b6f3c55-5d4f-4f43-9d8a-6a0c1b2e7f11","eventType":"TempleUpserted","schemaVersion":1,
             "occurredAt":"2026-12-08T03:00:00.123Z","producer":"program-temple-service","traceparent":null,
             "payload":{"templeUuid":"61373043-9d01-4d6b-82e7-f2e460af20fe",
              "ownerOperatorUuid":"5f0c7d2e-8a51-4c3e-9d0b-2a6f1e4b7c90","name":"테스트 사찰","regionCode":"SEOUL",
              "status":"PREPARING","statusChanging":false,"maxConcurrentCapacity":30,"sourceVersion":0}}
            """;
    private static final String LEGACY_FLAT_EVENT = """
            {"eventId":"0b6f3c55-5d4f-4f43-9d8a-6a0c1b2e7f11","eventType":"TempleUpserted",
             "templeUuid":"61373043-9d01-4d6b-82e7-f2e460af20fe",
             "ownerOperatorUuid":"5f0c7d2e-8a51-4c3e-9d0b-2a6f1e4b7c90"}
            """;

    private final ProcessedEventRepository processedEvents = mock(ProcessedEventRepository.class);
    private final TempleMemberRepository members = mock(TempleMemberRepository.class);
    private final TempleRolePermissionRepository permissions = mock(TempleRolePermissionRepository.class);
    private final TempleEventListener listener = new TempleEventListener(JsonMapper.builder().build(),
            VALIDATORS.getValidator(), new TempleMembershipService(processedEvents, members, permissions,
                    Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC)));

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATORS.close();
    }

    @BeforeEach
    void firstDelivery() {
        when(processedEvents.insertIfAbsent(anyString(), anyString(), any())).thenReturn(1);
        when(members.findByOperatorUuid(OWNER.toString())).thenReturn(Optional.empty());
    }

    @Test
    void createsOwnerMembershipAndThreeRolePermissions() {
        listener.receive(record(EVENT));

        verify(processedEvents).insertIfAbsent(EVENT_ID, "TempleUpserted", NOW);
        var member = ArgumentCaptor.forClass(TempleMember.class);
        verify(members).save(member.capture());
        assertThat(member.getValue().getOperatorUuid()).isEqualTo(OWNER);
        assertThat(member.getValue().getTempleUuid()).isEqualTo(TEMPLE);
        assertThat(member.getValue().getRole()).isEqualTo(TempleRole.OWNER);
        verify(permissions, times(3)).save(any(TempleRolePermission.class));
    }

    @Test
    void ignoresSameEventDeliveredAgain() {
        when(processedEvents.insertIfAbsent(anyString(), anyString(), any())).thenReturn(0);

        listener.receive(record(EVENT));

        verifyNoInteractions(members, permissions);
    }

    @Test
    void createsOnlyMissingRowsAndKeepsChangedPermissionsForSameTemple() {
        when(members.findByOperatorUuid(OWNER.toString()))
                .thenReturn(Optional.of(new TempleMember(OWNER, TEMPLE, TempleRole.OWNER)));
        when(permissions.existsByTempleUuidAndRole(TEMPLE.toString(), TempleRole.MANAGER)).thenReturn(true);
        when(permissions.existsByTempleUuidAndRole(TEMPLE.toString(), TempleRole.STAFF)).thenReturn(true);

        listener.receive(record(EVENT));

        verify(members, never()).save(any());
        var saved = ArgumentCaptor.forClass(TempleRolePermission.class);
        verify(permissions).save(saved.capture());
        assertThat(saved.getValue().allows(OperatorAction.TEMPLE_READ)).isTrue();
        assertThat(saved.getValue().allows(OperatorAction.BOOKING_CANCEL)).isFalse();
    }

    @Test
    void keepsMembershipWhenOwnerBelongsToAnotherTemple() {
        when(members.findByOperatorUuid(OWNER.toString()))
                .thenReturn(Optional.of(new TempleMember(OWNER, OTHER_TEMPLE, TempleRole.OWNER)));

        listener.receive(record(EVENT));

        verify(members, never()).save(any());
        verify(permissions, times(3)).save(any(TempleRolePermission.class));
    }

    @Test
    void keepsExistingOwnerOfTheTemple() {
        when(members.existsByTempleUuidAndRole(TEMPLE.toString(), TempleRole.OWNER)).thenReturn(true);

        listener.receive(record(EVENT));

        verify(members, never()).save(any());
        verify(permissions, times(3)).save(any(TempleRolePermission.class));
    }

    @Test
    void ignoresOtherTempleEventTypes() {
        listener.receive(record(EVENT.replace("TempleUpserted", "TempleStatusChanged")));

        verifyNoInteractions(processedEvents, members, permissions);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "[]",
            "{\"eventType\":\"TempleUpserted\"}",
            "{\"eventId\":\"x\",\"eventType\":\"TempleUpserted\"}",
            "{\"templeUuid\":\"61373043-9d01-4d6b-82e7-f2e460af20fe\"}"
    })
    void rejectsMalformedEventWithoutRetry(String value) {
        assertThrows(InvalidEventException.class, () -> listener.receive(record(value)));

        verifyNoInteractions(processedEvents, members, permissions);
    }

    @Test
    void ignoresUnknownPayloadFieldsAndReadsIdsInsidePayload() {
        listener.receive(record(EVENT.replace("\"sourceVersion\":0", "\"sourceVersion\":0,\"newField\":{\"a\":1}")));

        verify(processedEvents).insertIfAbsent(EVENT_ID, "TempleUpserted", NOW);
        verify(members).save(any(TempleMember.class));
    }

    @Test
    void rejectsLegacyFlatFormat() {
        assertThrows(InvalidEventException.class, () -> listener.receive(record(LEGACY_FLAT_EVENT)));

        verifyNoInteractions(processedEvents, members, permissions);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"schemaVersion\":2", "\"schemaVersion\":\"1\"", "\"schemaVersion\":null"})
    void rejectsUnknownSchemaVersion(String schemaVersion) {
        assertThrows(InvalidEventException.class,
                () -> listener.receive(record(EVENT.replace("\"schemaVersion\":1", schemaVersion))));

        verifyNoInteractions(processedEvents, members, permissions);
    }

    @Test
    void rejectsMissingPayloadFieldOrNonObjectPayload() {
        assertThrows(InvalidEventException.class, () -> listener.receive(record(
                EVENT.replace("\"ownerOperatorUuid\":\"5f0c7d2e-8a51-4c3e-9d0b-2a6f1e4b7c90\",", ""))));
        assertThrows(InvalidEventException.class, () -> listener.receive(record("{\"eventId\":\"" + EVENT_ID
                + "\",\"eventType\":\"TempleUpserted\",\"schemaVersion\":1,\"payload\":\"x\"}")));

        verifyNoInteractions(processedEvents, members, permissions);
    }

    @Test
    void rejectsRecordKeyThatDiffersFromPayloadTemple() {
        assertThrows(InvalidEventException.class, () -> listener.receive(
                new ConsumerRecord<>("nirvana.temple.temple-upserted", 0, 0, OTHER_TEMPLE.toString(), EVENT)));

        verifyNoInteractions(processedEvents, members, permissions);
    }

    @Test
    void defaultPermissionsMatchSpecificationSheet() {
        var manager = TempleRolePermission.defaults(TEMPLE, TempleRole.MANAGER);
        var staff = TempleRolePermission.defaults(TEMPLE, TempleRole.STAFF);
        var trainee = TempleRolePermission.defaults(TEMPLE, TempleRole.TRAINEE);
        var columns = EnumSet.range(OperatorAction.TEMPLE_READ, OperatorAction.NOTICE_MANAGE);

        assertThat(columns).allMatch(manager::allows);
        assertThat(columns.stream().filter(staff::allows)).containsExactlyInAnyOrder(
                OperatorAction.TEMPLE_READ, OperatorAction.PROGRAM_READ, OperatorAction.SCHEDULE_READ,
                OperatorAction.BOOKING_READ, OperatorAction.BOOKING_CANCEL, OperatorAction.BOOKING_ATTENDANCE,
                OperatorAction.PAYMENT_READ, OperatorAction.REVIEW_READ, OperatorAction.STAMP_READ,
                OperatorAction.STAMP_UPDATE);
        assertThat(columns.stream().filter(trainee::allows)).containsExactlyInAnyOrder(
                OperatorAction.TEMPLE_READ, OperatorAction.PROGRAM_READ, OperatorAction.SCHEDULE_READ,
                OperatorAction.BOOKING_READ, OperatorAction.REVIEW_READ, OperatorAction.STAMP_READ);
        assertThat(columns.stream().filter(trainee::allows)).noneMatch(OperatorAction::write);
        assertThrows(IllegalArgumentException.class, () -> TempleRolePermission.defaults(TEMPLE, TempleRole.OWNER));
    }

    private static ConsumerRecord<String, String> record(String value) {
        return new ConsumerRecord<>("nirvana.temple.temple-upserted", 0, 0, TEMPLE.toString(), value);
    }
}
