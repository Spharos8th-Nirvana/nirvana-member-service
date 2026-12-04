package com.nirvana.member.dto.request;

import com.nirvana.member.domain.OperatorAction;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record OperatorAuthorizationRequest(
        @NotNull UUID operatorUuid,
        @NotNull UUID templeUuid,
        @NotNull OperatorAction action
) {
}
