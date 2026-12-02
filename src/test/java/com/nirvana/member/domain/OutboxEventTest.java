package com.nirvana.member.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class OutboxEventTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);

    @Test
    void doublesRetryDelayUpToFiveMinutes() {
        var event = pending();

        event.recordFailure(NOW, "TimeoutException");
        assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(2));
        event.recordFailure(NOW, "TimeoutException");
        assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(4));
        for (int i = 0; i < 6; i++) {
            event.recordFailure(NOW, "TimeoutException");
        }
        assertThat(event.getAttemptCount()).isEqualTo(8);
        assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(256));
        event.recordFailure(NOW, "TimeoutException");
        assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(300));
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PENDING);
    }

    @Test
    void failsOnTenthFailure() {
        var event = pending();

        for (int i = 1; i < OutboxEvent.MAX_ATTEMPTS; i++) {
            event.recordFailure(NOW, "TimeoutException");
        }
        assertThat(event.isFailed()).isFalse();
        event.recordFailure(NOW, "TimeoutException");

        assertThat(event.isFailed()).isTrue();
        assertThat(event.getAttemptCount()).isEqualTo(OutboxEvent.MAX_ATTEMPTS);
        assertThat(event.getLastError()).isEqualTo("TimeoutException");
    }

    @Test
    void clearsErrorWhenPublishedAndTruncatesLongErrors() {
        var event = pending();
        event.recordFailure(NOW, "x".repeat(600));
        assertThat(event.getLastError()).hasSize(500);

        event.markPublished(NOW);

        assertThat(event.getStatus()).isEqualTo(OutboxEvent.Status.PUBLISHED);
        assertThat(event.getPublishedAt()).isEqualTo(NOW);
        assertThat(event.getLastError()).isNull();
    }

    private static OutboxEvent pending() {
        return new OutboxEvent("bc3988dd-fd56-4eed-b359-ee6d63b7076a", "USER",
                "74497355-d7cb-494f-8220-e9eb186c1e8c", "ProfileCreated", "{}", NOW);
    }
}
