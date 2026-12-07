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

/** 운영자의 사찰 소속(templeMembers). 운영자는 한 사찰에만 소속된다 (MEM-12). */
@Entity
@Table(name = "templeMembers")
public class TempleMember {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 36)
    private String uuid;

    @Column(nullable = false, updatable = false, length = 36)
    private String operatorUuid;

    @Column(nullable = false, length = 36)
    private String templeUuid;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TempleRole role;

    @Column(nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected TempleMember() {
    }

    public TempleMember(UUID operatorUuid, UUID templeUuid, TempleRole role) {
        this.uuid = UUID.randomUUID().toString();
        this.operatorUuid = operatorUuid.toString();
        this.templeUuid = templeUuid.toString();
        this.role = role;
    }

    public UUID getOperatorUuid() {
        return UUID.fromString(operatorUuid);
    }

    public UUID getTempleUuid() {
        return UUID.fromString(templeUuid);
    }

    public TempleRole getRole() {
        return role;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** OWNER가 아닌 직원의 역할을 바꾼다 (MEM-13). OWNER 지정·변경은 이번 범위가 아니다. */
    public void changeRole(TempleRole newRole) {
        if (role == TempleRole.OWNER || newRole == TempleRole.OWNER) {
            throw new IllegalArgumentException("OWNER 역할은 바꿀 수 없습니다.");
        }
        this.role = newRole;
    }

    public boolean belongsTo(UUID templeUuid) {
        return this.templeUuid.equals(templeUuid.toString());
    }
}
