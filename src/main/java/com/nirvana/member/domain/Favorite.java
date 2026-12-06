package com.nirvana.member.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;

/** 회원의 사찰·프로그램 즐겨찾기(favorites). 회원·대상 종류·대상 UUID마다 한 행이다 (MEM-40). */
@Entity
@Table(name = "favorites")
public class Favorite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "userUuid", nullable = false, length = 36)
    private String userUuid;

    @Enumerated(EnumType.STRING)
    @Column(name = "targetType", nullable = false)
    private FavoriteTargetType targetType;

    @Column(name = "targetUuid", nullable = false, length = 36)
    private String targetUuid;

    /** 추가 시각(UTC). 저장은 고유 제약을 쓰는 네이티브 쿼리로 한다. */
    @Column(name = "createdAt", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Favorite() {
    }

    public Favorite(UUID userUuid, FavoriteTargetType targetType, UUID targetUuid, LocalDateTime createdAt) {
        this.userUuid = userUuid.toString();
        this.targetType = targetType;
        this.targetUuid = targetUuid.toString();
        this.createdAt = createdAt;
    }

    public FavoriteTargetType getTargetType() {
        return targetType;
    }

    public UUID getTargetUuid() {
        return UUID.fromString(targetUuid);
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
