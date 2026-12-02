package com.nirvana.member.integration;

import com.nirvana.member.domain.OutboxEvent;
import com.nirvana.member.dto.event.ProfileCreated;
import com.nirvana.member.repository.OutboxEventRepository;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** outboxEvents의 ProfileCreated를 Kafka로 옮긴다. 키는 회원 UUID라 같은 회원의 이벤트 순서가 유지된다. */
@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "member.outbox", name = "publishing-enabled", matchIfMissing = true)
@EnableScheduling
class ProfileCreatedOutboxPublisher {
    private static final int BATCH_SIZE = 20;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final OutboxEventRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transaction;
    private final String topic;

    ProfileCreatedOutboxPublisher(OutboxEventRepository outbox, KafkaTemplate<String, String> kafka,
                                  PlatformTransactionManager manager,
                                  @Value("${member.profile-events.completed-topic}") String topic) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.topic = topic;
        this.transaction = new TransactionTemplate(manager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Scheduled(fixedDelayString = "${member.outbox.publish-interval-ms}")
    void publishPending() {
        for (int i = 0; i < BATCH_SIZE; i++) {
            if (!Boolean.TRUE.equals(transaction.execute(status -> outbox
                    .lockNextPending(ProfileCreated.TYPE, LocalDateTime.now(SEOUL))
                    .map(this::publish)
                    .orElse(false)))) {
                return;
            }
        }
    }

    /** 성공하면 true. 실패하면 재시도를 예약하고 false를 돌려 이번 회차를 멈춘다. */
    boolean publish(OutboxEvent event) {
        try {
            kafka.send(topic, event.getAggregateUuid(), event.getPayload()).get(6, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Outbox publishing interrupted", exception);
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            if (event.recordFailure(LocalDateTime.now(SEOUL), exception.getClass().getSimpleName())) {
                log.error("Outbox event moved to FAILED after {} attempts. eventId={} eventType={}",
                        OutboxEvent.MAX_ATTEMPTS, event.getEventId(), event.getEventType());
            }
            return false;
        }
        event.markPublished(LocalDateTime.now(SEOUL));
        return true;
    }
}
