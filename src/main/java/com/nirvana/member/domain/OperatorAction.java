package com.nirvana.member.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 운영자 업무 권한 확인에 쓰는 작업. 요청·응답에는 {@link #code()}를 쓴다.
 * <ul>
 *   <li>권한 컬럼 작업: templeRolePermissions의 같은 이름 컬럼으로 판단한다 (MEM-27).</li>
 *   <li>OWNER 전용 작업: 권한 표에 저장하지 않고 OWNER 역할로만 허용한다 (MEM-22·31).</li>
 * </ul>
 * write가 true인 작업은 TRAINEE에게 항상 거부한다 (MEM-26·27).
 */
public enum OperatorAction {
    TEMPLE_READ("templeRead", Kind.READ),
    PROGRAM_READ("programRead", Kind.READ),
    PROGRAM_CREATE("programCreate", Kind.WRITE),
    PROGRAM_UPDATE("programUpdate", Kind.WRITE),
    PROGRAM_STATUS_UPDATE("programStatusUpdate", Kind.WRITE),
    SCHEDULE_READ("scheduleRead", Kind.READ),
    SCHEDULE_CREATE("scheduleCreate", Kind.WRITE),
    SCHEDULE_UPDATE("scheduleUpdate", Kind.WRITE),
    SCHEDULE_STATUS_UPDATE("scheduleStatusUpdate", Kind.WRITE),
    BOOKING_READ("bookingRead", Kind.READ),
    BOOKING_CANCEL("bookingCancel", Kind.WRITE),
    BOOKING_ATTENDANCE("bookingAttendance", Kind.WRITE),
    PAYMENT_READ("paymentRead", Kind.READ),
    REFUND_READ("refundRead", Kind.READ),
    REVIEW_READ("reviewRead", Kind.READ),
    REVIEW_MANAGE("reviewManage", Kind.WRITE),
    STAMP_READ("stampRead", Kind.READ),
    STAMP_UPDATE("stampUpdate", Kind.WRITE),
    NOTICE_MANAGE("noticeManage", Kind.WRITE),

    TEMPLE_UPDATE("templeUpdate", Kind.OWNER_ONLY),
    TEMPLE_STATUS_UPDATE("templeStatusUpdate", Kind.OWNER_ONLY),
    TEMPLE_CAPACITY_UPDATE("templeCapacityUpdate", Kind.OWNER_ONLY),
    STAFF_CREATE("staffCreate", Kind.OWNER_ONLY),
    STAFF_DELETE("staffDelete", Kind.OWNER_ONLY),
    STAFF_ROLE_UPDATE("staffRoleUpdate", Kind.OWNER_ONLY),
    ROLE_PERMISSION_UPDATE("rolePermissionUpdate", Kind.OWNER_ONLY);

    private static final Map<String, OperatorAction> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(OperatorAction::code, Function.identity()));

    private final String code;
    private final Kind kind;

    OperatorAction(String code, Kind kind) {
        this.code = code;
        this.kind = kind;
    }

    @JsonCreator
    public static OperatorAction fromCode(String code) {
        OperatorAction action = BY_CODE.get(code);
        if (action == null) {
            throw new IllegalArgumentException("Unknown operator action: " + code);
        }
        return action;
    }

    @JsonValue
    public String code() {
        return code;
    }

    public boolean ownerOnly() {
        return kind == Kind.OWNER_ONLY;
    }

    public boolean write() {
        return kind != Kind.READ;
    }

    private enum Kind {
        READ,
        WRITE,
        OWNER_ONLY
    }
}
