package com.nirvana.member.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 사찰별 역할 권한(templeRolePermissions). MANAGER·STAFF·TRAINEE만 행을 가진다.
 * OWNER와 OWNER 전용 작업은 이 표에 저장하지 않는다 (MEM-27·31).
 */
@Entity
@Table(name = "templeRolePermissions")
public class TempleRolePermission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 36)
    private String templeUuid;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TempleRole role;

    private boolean templeRead;
    private boolean programRead;
    private boolean programCreate;
    private boolean programUpdate;
    private boolean programStatusUpdate;
    private boolean scheduleRead;
    private boolean scheduleCreate;
    private boolean scheduleUpdate;
    private boolean scheduleStatusUpdate;
    private boolean bookingRead;
    private boolean bookingCancel;
    private boolean bookingAttendance;
    private boolean paymentRead;
    private boolean refundRead;
    private boolean reviewRead;
    private boolean reviewManage;
    private boolean stampRead;
    private boolean stampUpdate;
    private boolean noticeManage;

    /** 신규 사찰 역할별 기본 권한. 명세 'Member 기본 권한' 시트 값이다 (MEM-24). */
    private static final Map<TempleRole, Set<OperatorAction>> DEFAULTS = Map.of(
            TempleRole.MANAGER, EnumSet.of(
                    OperatorAction.TEMPLE_READ, OperatorAction.PROGRAM_READ, OperatorAction.PROGRAM_CREATE,
                    OperatorAction.PROGRAM_UPDATE, OperatorAction.PROGRAM_STATUS_UPDATE, OperatorAction.SCHEDULE_READ,
                    OperatorAction.SCHEDULE_CREATE, OperatorAction.SCHEDULE_UPDATE,
                    OperatorAction.SCHEDULE_STATUS_UPDATE, OperatorAction.BOOKING_READ,
                    OperatorAction.BOOKING_CANCEL, OperatorAction.BOOKING_ATTENDANCE, OperatorAction.PAYMENT_READ,
                    OperatorAction.REFUND_READ, OperatorAction.REVIEW_READ, OperatorAction.REVIEW_MANAGE,
                    OperatorAction.STAMP_READ, OperatorAction.STAMP_UPDATE, OperatorAction.NOTICE_MANAGE),
            TempleRole.STAFF, EnumSet.of(
                    OperatorAction.TEMPLE_READ, OperatorAction.PROGRAM_READ, OperatorAction.SCHEDULE_READ,
                    OperatorAction.BOOKING_READ, OperatorAction.BOOKING_CANCEL, OperatorAction.BOOKING_ATTENDANCE,
                    OperatorAction.PAYMENT_READ, OperatorAction.REVIEW_READ, OperatorAction.STAMP_READ,
                    OperatorAction.STAMP_UPDATE),
            TempleRole.TRAINEE, EnumSet.of(
                    OperatorAction.TEMPLE_READ, OperatorAction.PROGRAM_READ, OperatorAction.SCHEDULE_READ,
                    OperatorAction.BOOKING_READ, OperatorAction.REVIEW_READ, OperatorAction.STAMP_READ));

    protected TempleRolePermission() {
    }

    /** 신규 사찰의 역할 권한 행을 기본값으로 만든다. MANAGER·STAFF·TRAINEE만 받는다. */
    public static TempleRolePermission defaults(UUID templeUuid, TempleRole role) {
        Set<OperatorAction> granted = DEFAULTS.get(role);
        if (granted == null) {
            throw new IllegalArgumentException("기본 권한이 없는 역할이다: " + role);
        }
        return new TempleRolePermission(templeUuid, role, granted);
    }

    /** granted에 든 권한 컬럼 작업만 허용한다. OWNER 역할과 OWNER 전용 작업은 받지 않는다. */
    public TempleRolePermission(UUID templeUuid, TempleRole role, Set<OperatorAction> granted) {
        if (role == TempleRole.OWNER) {
            throw new IllegalArgumentException("OWNER는 역할 권한 행을 갖지 않는다.");
        }
        this.templeUuid = templeUuid.toString();
        this.role = role;
        granted.forEach(this::grant);
    }

    private void grant(OperatorAction action) {
        switch (action) {
            case TEMPLE_READ -> templeRead = true;
            case PROGRAM_READ -> programRead = true;
            case PROGRAM_CREATE -> programCreate = true;
            case PROGRAM_UPDATE -> programUpdate = true;
            case PROGRAM_STATUS_UPDATE -> programStatusUpdate = true;
            case SCHEDULE_READ -> scheduleRead = true;
            case SCHEDULE_CREATE -> scheduleCreate = true;
            case SCHEDULE_UPDATE -> scheduleUpdate = true;
            case SCHEDULE_STATUS_UPDATE -> scheduleStatusUpdate = true;
            case BOOKING_READ -> bookingRead = true;
            case BOOKING_CANCEL -> bookingCancel = true;
            case BOOKING_ATTENDANCE -> bookingAttendance = true;
            case PAYMENT_READ -> paymentRead = true;
            case REFUND_READ -> refundRead = true;
            case REVIEW_READ -> reviewRead = true;
            case REVIEW_MANAGE -> reviewManage = true;
            case STAMP_READ -> stampRead = true;
            case STAMP_UPDATE -> stampUpdate = true;
            case NOTICE_MANAGE -> noticeManage = true;
            case TEMPLE_UPDATE, TEMPLE_STATUS_UPDATE, TEMPLE_CAPACITY_UPDATE, STAFF_CREATE, STAFF_DELETE,
                 STAFF_ROLE_UPDATE, ROLE_PERMISSION_UPDATE ->
                    throw new IllegalArgumentException("OWNER 전용 작업은 역할 권한에 저장하지 않는다: " + action.code());
        }
    }

    /** 권한 컬럼 작업의 허용 여부. OWNER 전용 작업은 이 표에 없으므로 false다. */
    public boolean allows(OperatorAction action) {
        return switch (action) {
            case TEMPLE_READ -> templeRead;
            case PROGRAM_READ -> programRead;
            case PROGRAM_CREATE -> programCreate;
            case PROGRAM_UPDATE -> programUpdate;
            case PROGRAM_STATUS_UPDATE -> programStatusUpdate;
            case SCHEDULE_READ -> scheduleRead;
            case SCHEDULE_CREATE -> scheduleCreate;
            case SCHEDULE_UPDATE -> scheduleUpdate;
            case SCHEDULE_STATUS_UPDATE -> scheduleStatusUpdate;
            case BOOKING_READ -> bookingRead;
            case BOOKING_CANCEL -> bookingCancel;
            case BOOKING_ATTENDANCE -> bookingAttendance;
            case PAYMENT_READ -> paymentRead;
            case REFUND_READ -> refundRead;
            case REVIEW_READ -> reviewRead;
            case REVIEW_MANAGE -> reviewManage;
            case STAMP_READ -> stampRead;
            case STAMP_UPDATE -> stampUpdate;
            case NOTICE_MANAGE -> noticeManage;
            case TEMPLE_UPDATE, TEMPLE_STATUS_UPDATE, TEMPLE_CAPACITY_UPDATE, STAFF_CREATE, STAFF_DELETE,
                 STAFF_ROLE_UPDATE, ROLE_PERMISSION_UPDATE -> false;
        };
    }
}
