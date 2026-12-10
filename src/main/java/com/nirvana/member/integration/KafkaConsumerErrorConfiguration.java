package com.nirvana.member.integration;

import com.nirvana.member.exception.InvalidEventException;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.KafkaUtils;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.BackOffExecution;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * 모든 Kafka 리스너의 소비 실패 처리 (통합본 K-15·K-16).
 * 형식 오류는 재시도 없이 DLT + WARN, 그 밖(DB 오류 등)은 1초부터 2배씩 최대 60초 간격으로 누적 10분 재시도한 뒤 DLT + ERROR.
 * DLT는 `nirvana.dlt.{컨슈머 그룹}`의 원본과 같은 파티션이다. 원인을 고친 뒤 원본 토픽으로 다시 보내면 eventId 중복 처리로 안전하다.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
class KafkaConsumerErrorConfiguration {
    static final String DLT_PREFIX = "nirvana.dlt.";
    static final long INITIAL_INTERVAL_MS = 1_000;
    static final double MULTIPLIER = 2.0;
    static final long MAX_INTERVAL_MS = 60_000;
    static final long MAX_ELAPSED_MS = 600_000;

    @Bean
    DefaultErrorHandler kafkaConsumerErrorHandler(KafkaTemplate<String, String> kafka) {
        var deadLetters = new DeadLetterPublishingRecoverer(kafka,
                (record, exception) -> deadLetterPartition(record, KafkaUtils.getConsumerGroupId()));
        var handler = new DefaultErrorHandler((record, exception) -> {
            deadLetters.accept(record, exception);
            // 개인정보가 없도록 payload 대신 위치만 남긴다 (K-18).
            if (isInvalidEvent(exception)) {
                log.warn("Invalid Kafka event sent to DLT. topic={} partition={} offset={}",
                        record.topic(), record.partition(), record.offset());
            } else {
                log.error("Kafka event sent to DLT after retries. topic={} partition={} offset={} error={}",
                        record.topic(), record.partition(), record.offset(), rootCause(exception).getClass().getName());
            }
        }, backOff());
        handler.addNotRetryableExceptions(InvalidEventException.class);
        return handler;
    }

    static BackOff backOff() {
        var exponential = new ExponentialBackOff(INITIAL_INTERVAL_MS, MULTIPLIER);
        exponential.setMaxInterval(MAX_INTERVAL_MS);
        return () -> {
            BackOffExecution execution = exponential.start();
            return new BackOffExecution() {
                private long remaining = MAX_ELAPSED_MS;

                @Override
                public long nextBackOff() {
                    if (remaining == 0) {
                        return STOP;
                    }
                    long interval = Math.min(execution.nextBackOff(), remaining);
                    remaining -= interval;
                    return interval;
                }
            };
        };
    }

    static TopicPartition deadLetterPartition(ConsumerRecord<?, ?> record, String groupId) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalStateException("Consumer group is unknown; cannot resolve DLT");
        }
        return new TopicPartition(DLT_PREFIX + groupId, record.partition());
    }

    static boolean isInvalidEvent(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof InvalidEventException) {
                return true;
            }
        }
        return false;
    }

    private static Throwable rootCause(Throwable exception) {
        Throwable cause = exception;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }
}
