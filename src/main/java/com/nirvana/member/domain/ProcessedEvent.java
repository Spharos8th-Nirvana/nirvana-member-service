package com.nirvana.member.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 받아서 처리한 이벤트 기록(processedEvents). eventId 고유 제약으로 같은 이벤트의 중복 처리를 막는다. */
@Getter
@Entity
@Table(name = "processedEvents")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProcessedEvent {
    @Id
    @Column(name = "eventId", nullable = false, updatable = false, length = 36)
    private String eventId;

    @Column(name = "eventType", nullable = false, updatable = false, length = 80)
    private String eventType;

    @Column(name = "processedAt", nullable = false, updatable = false)
    private LocalDateTime processedAt;
}
