package com.nirvana.member.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nirvana.member.domain.OutboxEvent;
import com.nirvana.member.repository.OutboxEventRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.LoggingProducerListener;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

@ExtendWith(OutputCaptureExtension.class)
class OutboxRelayTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);
    private static final String TOPIC = "nirvana.member.profile-created";
    private static final String UPDATED_TOPIC = "nirvana.member.profile-updated";
    private static final String EVENT_ID = "bc3988dd-fd56-4eed-b359-ee6d63b7076a";
    private static final String USER_UUID = "74497355-d7cb-494f-8220-e9eb186c1e8c";
    private static final String PAYLOAD = """
            {"eventType":"ProfileCreated","userUuid":"74497355-d7cb-494f-8220-e9eb186c1e8c","requestEventId":"x"}""";

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final OutboxRelay relay = new OutboxRelay(outbox, kafka, transactions,
            Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC), TOPIC, UPDATED_TOPIC);

    @BeforeEach
    void openTransaction() {
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    @Test
    void publishesWithUserUuidKeyAndMarksPublished() {
        var event = event("ProfileCreated");
        givenPending(event);
        when(kafka.send(TOPIC, USER_UUID, PAYLOAD)).thenReturn(CompletableFuture.completedFuture(sent()));

        assertThat(relay.publishNext()).isTrue();

        verify(kafka).send(TOPIC, USER_UUID, PAYLOAD);
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PUBLISHED);
        assertThat(event.getPublishedAt()).isEqualTo(NOW);
    }

    @Test
    void publishesNicknameChangeToUpdatedTopic() {
        var event = event("UserProfileUpdated");
        givenPending(event);
        when(kafka.send(UPDATED_TOPIC, USER_UUID, PAYLOAD)).thenReturn(CompletableFuture.completedFuture(sent()));

        assertThat(relay.publishNext()).isTrue();

        verify(kafka).send(UPDATED_TOPIC, USER_UUID, PAYLOAD);
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PUBLISHED);
    }

    @Test
    void claimsBeforeSendingSoACrashRetriesLater() {
        var event = event("ProfileCreated");
        givenPending(event);
        when(kafka.send(anyString(), anyString(), anyString())).thenAnswer(invocation -> {
            assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(OutboxRelay.CLAIM_SECONDS));
            return CompletableFuture.completedFuture(sent());
        });

        relay.publishNext();

        verify(transactions, times(2)).commit(any());
    }

    @Test
    void schedulesRetryAndStopsBatchWhenKafkaFails() {
        var event = event("ProfileCreated");
        givenPending(event);
        when(kafka.send(TOPIC, USER_UUID, PAYLOAD))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        relay.publishPending();

        verify(kafka, times(1)).send(anyString(), anyString(), anyString());
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PENDING);
        assertThat(event.getAttemptCount()).isEqualTo(1);
        assertThat(event.getLastError()).isEqualTo("IllegalStateException");
        assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(2));
    }

    @Test
    void logsRetryAsWarnAndOnlyFinalFailureAsError(CapturedOutput output) {
        var event = event("ProfileCreated");
        when(kafka.send(TOPIC, USER_UUID, PAYLOAD))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));
        when(outbox.lockClaim(EVENT_ID, OutboxEvent.Status.PENDING, NOW.plusSeconds(OutboxRelay.CLAIM_SECONDS)))
                .thenAnswer(invocation -> event.getStatus() == OutboxEvent.Status.PENDING
                        && event.getNextAttemptAt().equals(invocation.getArgument(2))
                        ? Optional.of(event) : Optional.empty());
        when(outbox.lockNextPending(NOW)).thenReturn(Optional.of(event));

        relay.publishNext();

        assertThat(output).contains("WARN").contains("Outbox publish failed, will retry. eventId=" + EVENT_ID)
                .doesNotContain("ERROR");

        for (int i = 1; i < OutboxEvent.MAX_ATTEMPTS; i++) {
            relay.publishNext();
        }

        assertThat(event.isFailed()).isTrue();
        assertThat(output).contains("ERROR").contains("Outbox event FAILED. eventId=" + EVENT_ID);
    }

    @Test
    void replacesSpringKafkaDefaultErrorLoggingListener() {
        assertThat(OutboxRelay.kafkaProducerListener()).isNotInstanceOf(LoggingProducerListener.class);
    }

    @Test
    void failsUnknownEventTypeWithoutSending() {
        var event = event("SomethingElse");
        givenPending(event);

        relay.publishNext();

        verify(kafka, never()).send(anyString(), anyString(), anyString());
        assertThat(event.isFailed()).isTrue();
    }

    @Test
    void doesNothingWhenNoEventIsDue() {
        when(outbox.lockNextPending(NOW)).thenReturn(Optional.empty());

        relay.publishPending();

        verify(outbox, times(1)).lockNextPending(NOW);
        verify(kafka, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void ignoresFailureAfterAnotherWorkerReclaimsEvent() {
        var event = event("ProfileCreated");
        givenPending(event);
        when(kafka.send(TOPIC, USER_UUID, PAYLOAD)).thenAnswer(invocation -> {
            event.claim(NOW.plusSeconds(2 * OutboxRelay.CLAIM_SECONDS));
            return CompletableFuture.failedFuture(new IllegalStateException("late failure"));
        });

        assertThat(relay.publishNext()).isFalse();

        verify(outbox).lockClaim(EVENT_ID, OutboxEvent.Status.PENDING, NOW.plusSeconds(OutboxRelay.CLAIM_SECONDS));
        assertThat(event.getAttemptCount()).isZero();
        assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(2 * OutboxRelay.CLAIM_SECONDS));
    }

    private void givenPending(OutboxEvent event) {
        when(outbox.lockNextPending(NOW)).thenReturn(Optional.of(event), Optional.empty());
        when(outbox.lockClaim(EVENT_ID, OutboxEvent.Status.PENDING, NOW.plusSeconds(OutboxRelay.CLAIM_SECONDS)))
                .thenAnswer(invocation -> event.getStatus() == OutboxEvent.Status.PENDING
                        && event.getNextAttemptAt().equals(invocation.getArgument(2))
                        ? Optional.of(event) : Optional.empty());
    }

    private static OutboxEvent event(String eventType) {
        return new OutboxEvent(EVENT_ID, "USER", USER_UUID, eventType, PAYLOAD, NOW);
    }

    private static SendResult<String, String> sent() {
        return new SendResult<>(null, null);
    }
}
