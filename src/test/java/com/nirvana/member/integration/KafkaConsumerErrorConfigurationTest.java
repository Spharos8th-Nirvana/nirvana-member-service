package com.nirvana.member.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.nirvana.member.exception.InvalidEventException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.util.backoff.BackOffExecution;

class KafkaConsumerErrorConfigurationTest {
    private static final ConsumerRecord<String, String> RECORD =
            new ConsumerRecord<>("nirvana.temple.temple", 2, 10L, "key", "{}");

    @Test
    void sendsToGroupDeadLetterTopicOnSamePartition() {
        var partition = KafkaConsumerErrorConfiguration.deadLetterPartition(RECORD, "member-temple-membership");

        assertThat(partition.topic()).isEqualTo("nirvana.dlt.member-temple-membership");
        assertThat(partition.partition()).isEqualTo(2);
        assertThrows(IllegalStateException.class,
                () -> KafkaConsumerErrorConfiguration.deadLetterPartition(RECORD, null));
    }

    @Test
    void recognizesWrappedInvalidEvent() {
        var wrapped = new ListenerExecutionFailedException("failed", new InvalidEventException());

        assertThat(KafkaConsumerErrorConfiguration.isInvalidEvent(wrapped)).isTrue();
        assertThat(KafkaConsumerErrorConfiguration.isInvalidEvent(new IllegalStateException("db"))).isFalse();
    }

    @Test
    void retriesFromOneSecondDoublingUpToOneMinuteForTenMinutes() {
        BackOffExecution execution = KafkaConsumerErrorConfiguration.backOff().start();
        long elapsed = 0;
        long previous = 0;
        int attempts = 0;
        for (long interval = execution.nextBackOff(); interval != BackOffExecution.STOP;
             interval = execution.nextBackOff()) {
            if (attempts == 0) {
                assertThat(interval).isEqualTo(1_000);
            }
            assertThat(interval).isLessThanOrEqualTo(60_000).isGreaterThanOrEqualTo(previous);
            previous = interval;
            elapsed += interval;
            attempts++;
        }
        assertThat(elapsed).isBetween(540_000L, 660_000L);
    }
}
