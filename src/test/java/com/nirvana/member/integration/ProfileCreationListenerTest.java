package com.nirvana.member.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nirvana.member.domain.OutboxEvent;
import com.nirvana.member.exception.InvalidEventException;
import com.nirvana.member.repository.FavoriteRepository;
import com.nirvana.member.repository.OutboxEventRepository;
import com.nirvana.member.repository.ProcessedEventRepository;
import com.nirvana.member.repository.UserProfileRepository;
import com.nirvana.member.service.UserProfileService;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;

class ProfileCreationListenerTest {
    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 1, 0);
    private static final String USER_UUID = "74497355-d7cb-494f-8220-e9eb186c1e8c";
    private static final String EVENT_ID = "bc3988dd-fd56-4eed-b359-ee6d63b7076a";
    private static final String OTHER_EVENT_ID = "b6a975dd-201f-41b1-abab-25a3c5c8be97";
    private static final String EVENT = """
            {"eventId":"bc3988dd-fd56-4eed-b359-ee6d63b7076a","eventType":"ProfileCreationRequested",
             "schemaVersion":1,"occurredAt":"2026-12-02T01:00:00Z","producer":"auth-service","traceparent":null,
             "payload":{"userUuid":"74497355-d7cb-494f-8220-e9eb186c1e8c","name":"테스트 회원","countryCode":"kr"}}
            """;
    private static final String LEGACY_FLAT_EVENT = """
            {"eventId":"bc3988dd-fd56-4eed-b359-ee6d63b7076a","eventType":"ProfileCreationRequested",
             "userUuid":"74497355-d7cb-494f-8220-e9eb186c1e8c","name":"테스트 회원","countryCode":"kr"}
            """;

    private final JsonMapper json = JsonMapper.builder().build();
    private final UserProfileRepository profiles = mock(UserProfileRepository.class);
    private final ProcessedEventRepository processedEvents = mock(ProcessedEventRepository.class);
    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final ProfileCreationListener listener = new ProfileCreationListener(json, VALIDATORS.getValidator(),
            new UserProfileService(profiles, processedEvents, outbox, mock(FavoriteRepository.class), json,
                    Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC), transactions));

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATORS.close();
    }

    @BeforeEach
    void openTransaction() {
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        when(processedEvents.insertIfAbsent(anyString(), anyString(), any())).thenReturn(1);
    }

    @Test
    void recordsProcessedEventProfileAndCompletionInOneTransaction() {
        listener.receive(record(EVENT));

        var order = inOrder(processedEvents, profiles, outbox, transactions);
        order.verify(processedEvents).insertIfAbsent(EVENT_ID, "ProfileCreationRequested", NOW);
        order.verify(profiles).saveAndFlush(argThat(profile -> profile.getUserUuid().toString().equals(USER_UUID)
                && profile.getName().equals("테스트 회원") && profile.getCountryCode().equals("KR")
                && profile.getNickname().matches("순례자[0-9]{6}")));
        order.verify(outbox, times(2)).save(any(OutboxEvent.class));
        order.verify(transactions).commit(any());
        verify(transactions, times(1)).getTransaction(any());
        verify(transactions, never()).rollback(any());
    }

    @Test
    void writesCompletionInAuthContractFormat() throws Exception {
        listener.receive(record(EVENT));

        var event = savedOutboxEvent("ProfileCreated");
        assertThat(event.getAggregateType()).isEqualTo("PROFILE");
        assertThat(event.getAggregateUuid()).isEqualTo(USER_UUID);
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PENDING);
        assertThat(event.getCreatedAt()).isEqualTo(NOW);
        var message = json.readTree(event.getPayload());
        assertThat(message.path("eventId").stringValue()).isEqualTo(event.getEventId());
        assertThat(message.path("eventType").stringValue()).isEqualTo("ProfileCreated");
        assertThat(message.path("schemaVersion").intValue()).isEqualTo(1);
        assertThat(message.path("occurredAt").stringValue()).isEqualTo("2026-12-02T01:00:00Z");
        assertThat(message.path("producer").stringValue()).isEqualTo("member-service");
        assertThat(message.has("traceparent")).isTrue();
        assertThat(message.path("traceparent").isNull()).isTrue();
        assertThat(message.size()).isEqualTo(7);
        var payload = message.path("payload");
        assertThat(payload.path("userUuid").stringValue()).isEqualTo(USER_UUID);
        assertThat(payload.path("requestEventId").stringValue()).isEqualTo(EVENT_ID);
        assertThat(payload.size()).isEqualTo(2);
    }

    @Test
    void writesFirstNicknameEventForCommunityWhenProfileIsCreated() throws Exception {
        listener.receive(record(EVENT));

        var event = savedOutboxEvent("UserProfileUpdated");
        assertThat(event.getAggregateType()).isEqualTo("PROFILE");
        assertThat(event.getAggregateUuid()).isEqualTo(USER_UUID);
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PENDING);
        assertThat(event.getCreatedAt()).isEqualTo(NOW);
        var message = json.readTree(event.getPayload());
        assertThat(message.path("eventId").stringValue()).isEqualTo(event.getEventId());
        assertThat(message.path("eventType").stringValue()).isEqualTo("UserProfileUpdated");
        assertThat(message.path("occurredAt").stringValue()).isEqualTo("2026-12-02T01:00:00Z");
        var payload = message.path("payload");
        assertThat(payload.path("userUuid").stringValue()).isEqualTo(USER_UUID);
        assertThat(payload.path("nickname").stringValue()).matches("순례자[0-9]{6}");
        assertThat(payload.path("sourceVersion").longValue())
                .isEqualTo(NOW.toInstant(ZoneOffset.UTC).toEpochMilli() * 1_000);
        assertThat(payload.size()).isEqualTo(3);
    }

    @Test
    void readsLegacyFlatFormatFromLegacyTopicDuringTransition() {
        listener.receive(new ConsumerRecord<>("nirvana.auth.profile-creation-requested", 0, 0L, USER_UUID, LEGACY_FLAT_EVENT));

        verify(processedEvents).insertIfAbsent(EVENT_ID, "ProfileCreationRequested", NOW);
        verify(profiles).saveAndFlush(argThat(profile -> profile.getUserUuid().toString().equals(USER_UUID)
                && profile.getCountryCode().equals("KR")));
    }

    @Test
    void rejectsUnknownSchemaVersionAndKeyMismatch() {
        assertThrows(InvalidEventException.class,
                () -> listener.receive(record(EVENT.replace("\"schemaVersion\":1", "\"schemaVersion\":2"))));
        assertThrows(InvalidEventException.class, () -> listener.receive(new ConsumerRecord<>(
                "nirvana.auth.profile-creation-requested", 0, 0L, OTHER_EVENT_ID, EVENT)));
        verifyNoInteractions(profiles, outbox);
    }

    @Test
    void preservesProfileAndQueuesCompletionAgainWhenSameEventIsRedelivered() {
        when(processedEvents.insertIfAbsent(eq(EVENT_ID), anyString(), any())).thenReturn(1, 0);

        listener.receive(record(EVENT));
        listener.receive(record(EVENT));

        verify(profiles, times(1)).saveAndFlush(any());
        verify(outbox, times(2)).save(argThat(event -> event.getEventType().equals("ProfileCreated")));
        verify(outbox, times(1)).save(argThat(event -> event.getEventType().equals("UserProfileUpdated")));
    }

    @Test
    void doesNotQueueAnotherCompletionWhileOneIsPending() {
        when(processedEvents.insertIfAbsent(eq(EVENT_ID), anyString(), any())).thenReturn(0);
        when(outbox.existsByAggregateUuidAndEventTypeAndStatus(USER_UUID, "ProfileCreated",
                OutboxEvent.Status.PENDING)).thenReturn(true);

        listener.receive(record(EVENT));

        verify(profiles, never()).saveAndFlush(any());
        verify(outbox, never()).save(any(OutboxEvent.class));
    }

    @Test
    void preservesExistingProfileForNewEventIdFromSameMember() {
        when(profiles.existsByUserUuid(USER_UUID)).thenReturn(true);

        listener.receive(record(EVENT.replace(EVENT_ID, OTHER_EVENT_ID)));

        verify(processedEvents).insertIfAbsent(OTHER_EVENT_ID, "ProfileCreationRequested", NOW);
        verify(profiles, never()).saveAndFlush(any());
        verify(outbox).save(argThat(event -> event.getPayload().contains(OTHER_EVENT_ID)));
        verify(outbox, never()).save(argThat(event -> event.getEventType().equals("UserProfileUpdated")));
    }

    @Test
    void rollsBackEverythingAndRetriesWithAnotherNicknameWhenInsertCollides() {
        when(profiles.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("Duplicate nickname",
                        new SQLException("Duplicate entry for key 'userProfiles.UK_userProfiles_nicknameActive'",
                                "23000", 1062)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        listener.receive(record(EVENT));

        var nicknames = ArgumentCaptor.forClass(String.class);
        verify(profiles, times(2)).countActiveNickname(nicknames.capture());
        assertNotEquals(nicknames.getAllValues().get(0), nicknames.getAllValues().get(1));
        verify(processedEvents, times(2)).insertIfAbsent(EVENT_ID, "ProfileCreationRequested", NOW);
        verify(transactions, times(1)).rollback(any());
        verify(transactions, times(1)).commit(any());
        verify(outbox, times(2)).save(any(OutboxEvent.class));
    }

    @Test
    void failsAfterFiveNicknameCollisionsSoKafkaRedeliversLater() {
        when(profiles.countActiveNickname(anyString())).thenReturn(1L);

        assertThrows(RuntimeException.class, () -> listener.receive(record(EVENT)));

        verify(transactions, times(5)).rollback(any());
        verify(outbox, never()).save(any(OutboxEvent.class));
    }

    @Test
    void skipsOtherEventTypesAndRejectsInvalidProfileData() {
        listener.receive(record(EVENT.replace("ProfileCreationRequested", "UserWithdrawn")));
        assertThrows(InvalidEventException.class,
                () -> listener.receive(record(EVENT.replace("\"kr\"", "\"zz\""))));
        verifyNoInteractions(profiles, outbox);
    }

    private OutboxEvent savedOutboxEvent(String eventType) {
        var saved = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox, times(2)).save(saved.capture());
        return saved.getAllValues().stream().filter(event -> event.getEventType().equals(eventType))
                .findFirst().orElseThrow();
    }

    private static ConsumerRecord<String, String> record(String body) {
        return new ConsumerRecord<>("nirvana.auth.profile-creation-requested", 0, 0L, USER_UUID, body);
    }
}
