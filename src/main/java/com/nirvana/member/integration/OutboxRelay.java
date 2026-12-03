package com.nirvana.member.integration;

import com.nirvana.member.domain.OutboxEvent;
import com.nirvana.member.dto.event.ProfileCreated;
import com.nirvana.member.dto.event.UserProfileUpdated;
import com.nirvana.member.repository.OutboxEventRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.ProducerListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * outboxEvents의 PENDING 이벤트를 Kafka로 보낸다.
 * 잠금·결과 기록은 각각 짧은 트랜잭션으로 하고, Kafka 전송은 트랜잭션 밖에서 기다린다.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "member.outbox", name = "publishing-enabled", matchIfMissing = true)
@EnableScheduling
class OutboxRelay {
    static final int BATCH_SIZE = 20;
    static final long CLAIM_SECONDS = 30;
    private static final long SEND_TIMEOUT_SECONDS = 6;

    private final OutboxEventRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final Map<String, String> topics;

    OutboxRelay(OutboxEventRepository outbox, KafkaTemplate<String, String> kafka,
                PlatformTransactionManager transactionManager, Clock clock,
                @Value("${member.profile-events.completed-topic}") String profileCreatedTopic,
                @Value("${member.profile-events.updated-topic}") String profileUpdatedTopic) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.clock = clock;
        this.topics = Map.of(ProfileCreated.TYPE, profileCreatedTopic, UserProfileUpdated.TYPE, profileUpdatedTopic);
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Scheduled(fixedDelayString = "${member.outbox.publish-interval-ms}")
    void publishPending() {
        for (int i = 0; i < BATCH_SIZE; i++) {
            if (!publishNext()) {
                return;
            }
        }
    }

    /** 1건을 보낸다. 보낼 건이 없거나 전송에 실패하면 false를 돌려 이번 주기를 멈춘다. */
    boolean publishNext() {
        Claimed claimed = transaction.execute(status -> outbox.lockNextPending(now())
                .map(event -> {
                    LocalDateTime claimedUntil = now().plusSeconds(CLAIM_SECONDS).truncatedTo(ChronoUnit.MICROS);
                    event.claim(claimedUntil);
                    return new Claimed(event.getEventId(), event.getEventType(),
                            event.getAggregateUuid(), event.getPayload(), claimedUntil);
                })
                .orElse(null));
        if (claimed == null) {
            return false;
        }
        String topic = topics.get(claimed.eventType());
        if (topic == null) {
            record(claimed, event -> event.markFailed("Unknown eventType: " + claimed.eventType()));
            return true;
        }
        String error = send(topic, claimed);
        if (error == null) {
            record(claimed, event -> event.markPublished(now()));
            return true;
        }
        record(claimed, event -> {
            event.recordFailure(now(), error);
            if (!event.isFailed()) {
                log.warn("Outbox publish failed, will retry. eventId={} eventType={} attemptCount={} lastError={} "
                                + "nextAttemptAt={}", event.getEventId(), event.getEventType(),
                        event.getAttemptCount(), event.getLastError(), event.getNextAttemptAt());
            }
        });
        return false;
    }

    /**
     * Spring Boot 기본 LoggingProducerListener를 대체한다. 기본값은 전송 실패마다 키와 payload를 담아 ERROR를 남기는데,
     * 발행기가 실패를 직접 기록하고 재시도하므로 재시도는 WARN, 최종 실패(FAILED)만 ERROR로 남긴다.
     * 현재 Member에서 Kafka로 보내는 곳은 이 발행기뿐이다.
     * KafkaTemplate이 이 빈을 필요로 하고 발행기는 KafkaTemplate을 주입받으므로, 순환 참조를 피하려고 static으로 둔다.
     */
    @Bean
    static ProducerListener<Object, Object> kafkaProducerListener() {
        return new ProducerListener<>() {
        };
    }

    private String send(String topic, Claimed claimed) {
        try {
            kafka.send(topic, claimed.key(), claimed.payload()).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return exception.getClass().getSimpleName();
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            return cause.getClass().getSimpleName();
        } catch (TimeoutException | RuntimeException exception) {
            return exception.getClass().getSimpleName();
        }
    }

    private void record(Claimed claimed, Consumer<OutboxEvent> change) {
        transaction.executeWithoutResult(status -> {
            var currentClaim = outbox.lockClaim(claimed.eventId(), OutboxEvent.Status.PENDING, claimed.claimedUntil());
            currentClaim.ifPresent(event -> {
                change.accept(event);
                if (event.isFailed()) {
                    log.error("Outbox event FAILED. eventId={} eventType={} attemptCount={} lastError={}",
                            event.getEventId(), event.getEventType(), event.getAttemptCount(), event.getLastError());
                }
            });
        });
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private record Claimed(String eventId, String eventType, String key, String payload, LocalDateTime claimedUntil) {
    }
}
