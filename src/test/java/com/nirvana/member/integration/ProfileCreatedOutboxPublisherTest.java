package com.nirvana.member.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nirvana.member.domain.OutboxEvent;
import com.nirvana.member.repository.OutboxEventRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class ProfileCreatedOutboxPublisherTest {
    private static final String USER_UUID = "74497355-d7cb-494f-8220-e9eb186c1e8c";
    private static final String TOPIC = "nirvana.member.profile-created";

    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final ProfileCreatedOutboxPublisher publisher =
            new ProfileCreatedOutboxPublisher(outbox, kafka, transactions, TOPIC);

    @BeforeEach
    void openTransaction() {
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    @Test
    void publishesWithUserKeyAndMarksPublished() {
        OutboxEvent event = pending();
        when(outbox.lockNextPending(eq("ProfileCreated"), any())).thenReturn(Optional.of(event), Optional.empty());
        when(kafka.send(TOPIC, USER_UUID, "{}")).thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishPending();

        verify(kafka).send(TOPIC, USER_UUID, "{}");
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PUBLISHED);
    }

    @Test
    void keepsEventPendingForRetryWhenKafkaFails() {
        OutboxEvent event = pending();
        when(kafka.send(TOPIC, USER_UUID, "{}")).thenReturn(CompletableFuture.failedFuture(new RuntimeException()));

        assertThat(publisher.publish(event)).isFalse();

        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PENDING);
    }

    @Test
    void movesToFailedAfterMaxAttempts() {
        OutboxEvent event = pending();
        when(kafka.send(TOPIC, USER_UUID, "{}")).thenReturn(CompletableFuture.failedFuture(new RuntimeException()));

        for (int i = 1; i < OutboxEvent.MAX_ATTEMPTS; i++) {
            publisher.publish(event);
            assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PENDING);
        }
        publisher.publish(event);

        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.FAILED);
    }

    private static OutboxEvent pending() {
        return new OutboxEvent("1f0c3c39-0d2b-4c8e-9a51-6f1f0f6c2a10", "PROFILE", USER_UUID, "ProfileCreated", "{}",
                LocalDateTime.of(2026, 12, 2, 9, 0));
    }
}
