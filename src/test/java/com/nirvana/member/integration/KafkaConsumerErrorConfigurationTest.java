package com.nirvana.member.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.nirvana.member.exception.InvalidEventException;
import java.util.ArrayList;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.util.backoff.BackOffExecution;

class KafkaConsumerErrorConfigurationTest {
    private static final ConsumerRecord<String, String> RECORD =
            new ConsumerRecord<>("nirvana.temple.temple-upserted", 2, 10L, "key", "{}");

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
    void retriesWithExponentialDelaysWithinTenMinutes() {
        BackOffExecution execution = KafkaConsumerErrorConfiguration.backOff().start();
        var delays = new ArrayList<Long>();
        for (long interval = execution.nextBackOff(); interval != BackOffExecution.STOP;
             interval = execution.nextBackOff()) {
            delays.add(interval);
        }

        assertThat(delays).startsWith(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L)
                .endsWith(60_000L, 57_000L);
        assertThat(delays).allMatch(interval -> interval > 0 && interval <= 60_000L);
        assertThat(delays.stream().mapToLong(Long::longValue).sum()).isEqualTo(600_000L);
    }
}
