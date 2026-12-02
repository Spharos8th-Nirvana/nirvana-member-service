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
import com.nirvana.member.repository.OutboxEventRepository;
import com.nirvana.member.repository.ProcessedEventRepository;
import com.nirvana.member.repository.UserProfileRepository;
import com.nirvana.member.service.UserProfileService;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.sql.SQLException;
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
    private static final String USER_UUID = "74497355-d7cb-494f-8220-e9eb186c1e8c";
    private static final String REQUEST_ID = "bc3988dd-fd56-4eed-b359-ee6d63b7076a";
    private static final String EVENT = """
            {"eventId":"bc3988dd-fd56-4eed-b359-ee6d63b7076a","eventType":"ProfileCreationRequested",
             "userUuid":"74497355-d7cb-494f-8220-e9eb186c1e8c","name":"테스트 회원","countryCode":"kr"}
            """;

    private final JsonMapper json = JsonMapper.builder().build();
    private final UserProfileRepository profiles = mock(UserProfileRepository.class);
    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final ProcessedEventRepository processedEvents = mock(ProcessedEventRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final ProfileCreationListener listener = new ProfileCreationListener(json, VALIDATORS.getValidator(),
            new UserProfileService(profiles, outbox, processedEvents, json, transactions));

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATORS.close();
    }

    @BeforeEach
    void openTransaction() {
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    @Test
    void commitsProcessedRecordProfileAndPendingCompletionTogether() {
        firstDelivery();

        listener.receive(record(EVENT));

        var order = inOrder(processedEvents, profiles, outbox, transactions);
        order.verify(processedEvents).markProcessed(eq(REQUEST_ID), eq("ProfileCreationRequested"), any());
        order.verify(profiles).saveAndFlush(argThat(profile -> profile.getUserUuid().toString().equals(USER_UUID)
                && profile.getName().equals("테스트 회원") && profile.getCountryCode().equals("KR")
                && profile.getNickname().matches("순례자[0-9]{6}")));
        order.verify(outbox).save(any(OutboxEvent.class));
        order.verify(transactions).commit(any());
        verify(transactions).commit(any());

        OutboxEvent saved = savedOutbox();
        assertThat(saved.getEventType()).isEqualTo("ProfileCreated");
        assertThat(saved.getAggregateUuid()).isEqualTo(USER_UUID);
        assertThat(saved.getStatus()).isEqualTo(OutboxEvent.Status.PENDING);
        var payload = json.readTree(saved.getPayload());
        assertThat(payload.path("eventId").stringValue()).isEqualTo(saved.getEventId());
        assertThat(payload.path("eventType").stringValue()).isEqualTo("ProfileCreated");
        assertThat(payload.path("userUuid").stringValue()).isEqualTo(USER_UUID);
        assertThat(payload.path("requestEventId").stringValue()).isEqualTo(REQUEST_ID);
    }

    @Test
    void preservesProfileAndSendsCompletionAgainOnRedelivery() {
        when(processedEvents.markProcessed(eq(REQUEST_ID), anyString(), any())).thenReturn(0);

        listener.receive(record(EVENT));

        verify(profiles, never()).saveAndFlush(any());
        verify(outbox).save(any(OutboxEvent.class));
    }

    @Test
    void preservesExistingProfileForNewRequest() {
        firstDelivery();
        when(profiles.existsByUserUuid(USER_UUID)).thenReturn(true);

        listener.receive(record(EVENT));

        verify(profiles, never()).saveAndFlush(any());
        verify(outbox).save(any(OutboxEvent.class));
    }

    @Test
    void reusesCompletionThatIsStillPending() {
        when(processedEvents.markProcessed(eq(REQUEST_ID), anyString(), any())).thenReturn(0);
        when(outbox.existsByAggregateUuidAndEventTypeAndStatus(USER_UUID, "ProfileCreated",
                OutboxEvent.Status.PENDING)).thenReturn(true);

        listener.receive(record(EVENT));

        verify(outbox, never()).save(any());
    }

    @Test
    void retriesWithAnotherNicknameWhenInsertCollides() {
        firstDelivery();
        when(profiles.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("Duplicate nickname",
                        new SQLException("Duplicate entry for key 'userProfiles.UK_userProfiles_nicknameActive'",
                                "23000", 1062)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        listener.receive(record(EVENT));

        var nicknames = ArgumentCaptor.forClass(String.class);
        verify(profiles, times(2)).countActiveNickname(nicknames.capture());
        assertNotEquals(nicknames.getAllValues().get(0), nicknames.getAllValues().get(1));
        verify(profiles, times(2)).saveAndFlush(any());
        verify(transactions).rollback(any());
        verify(outbox).save(any(OutboxEvent.class));
    }

    @Test
    void skipsOtherEventTypesAndRejectsInvalidProfileData() {
        listener.receive(record(EVENT.replace("ProfileCreationRequested", "UserWithdrawn")));
        assertThrows(ProfileCreationListener.InvalidProfileCreationEvent.class,
                () -> listener.receive(record(EVENT.replace("\"kr\"", "\"zz\""))));
        verifyNoInteractions(profiles, outbox, processedEvents);
    }

    private void firstDelivery() {
        when(processedEvents.markProcessed(eq(REQUEST_ID), anyString(), any())).thenReturn(1);
    }

    private OutboxEvent savedOutbox() {
        var saved = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox).save(saved.capture());
        return saved.getValue();
    }

    private static ConsumerRecord<String, String> record(String body) {
        return new ConsumerRecord<>("nirvana.auth.user", 0, 0L, USER_UUID, body);
    }
}
