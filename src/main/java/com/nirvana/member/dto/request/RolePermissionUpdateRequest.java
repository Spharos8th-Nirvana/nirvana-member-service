package com.nirvana.member.dto.request;

import com.nirvana.member.domain.OperatorAction;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 역할 권한 수정 요청 (MEM-26·27). 보낸 권한만 바꾼다.
 * 키는 권한 컬럼 이름(templeRead 등 19개)만 받고 OWNER 전용 작업과 정의되지 않은 이름은 거부한다.
 */
public record RolePermissionUpdateRequest(
        @Schema(example = "{\"programUpdate\": true, \"bookingCancel\": false}")
        @NotEmpty Map<String, @NotNull Boolean> permissions
) {
    private static final Set<String> PERMISSION_CODES = Arrays.stream(OperatorAction.values())
            .filter(action -> !action.ownerOnly())
            .map(OperatorAction::code)
            .collect(Collectors.toUnmodifiableSet());

    @Schema(hidden = true)
    @AssertTrue(message = "정의된 권한 이름만 보낼 수 있습니다.")
    public boolean isKnownPermissions() {
        return permissions == null || PERMISSION_CODES.containsAll(permissions.keySet());
    }

    /** 검증을 통과한 요청에서만 호출한다. */
    public Map<OperatorAction, Boolean> changes() {
        Map<OperatorAction, Boolean> changes = new EnumMap<>(OperatorAction.class);
        permissions.forEach((code, value) -> changes.put(OperatorAction.fromCode(code), value));
        return changes;
    }
}
