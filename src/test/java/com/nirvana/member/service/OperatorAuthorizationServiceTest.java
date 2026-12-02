package com.nirvana.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nirvana.member.domain.OperatorAction;
import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.domain.TempleRolePermission;
import com.nirvana.member.dto.result.AuthorizationResult;
import com.nirvana.member.dto.result.AuthorizationResult.DenyReason;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.repository.TempleMemberRepository;
import com.nirvana.member.repository.TempleRolePermissionRepository;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class OperatorAuthorizationServiceTest {
    private static final UUID OPERATOR = UUID.fromString("5f0c7d2e-8a51-4c3e-9d0b-2a6f1e4b7c90");
    private static final UUID TEMPLE = UUID.fromString("61373043-9d01-4d6b-82e7-f2e460af20fe");
    private static final UUID OTHER_TEMPLE = UUID.fromString("3a55512b-2cfd-4d5e-afb1-2760581d6b7f");

    private final TempleMemberRepository members = mock(TempleMemberRepository.class);
    private final TempleRolePermissionRepository permissions = mock(TempleRolePermissionRepository.class);
    private final OperatorAuthorizationService service = new OperatorAuthorizationService(members, permissions);

    @Test
    void deniesOperatorWithoutMembership() {
        assertThat(check(OperatorAction.PROGRAM_READ))
                .isEqualTo(AuthorizationResult.deny(null, DenyReason.NOT_MEMBER));
    }

    @Test
    void deniesOperatorOfAnotherTempleWithoutRevealingRole() {
        givenMember(TempleRole.OWNER, OTHER_TEMPLE);

        assertThat(check(OperatorAction.PROGRAM_READ))
                .isEqualTo(AuthorizationResult.deny(null, DenyReason.OTHER_TEMPLE));
    }

    @ParameterizedTest
    @EnumSource(OperatorAction.class)
    void allowsOwnerEveryActionWithoutReadingRolePermissions(OperatorAction action) {
        givenMember(TempleRole.OWNER, TEMPLE);

        assertThat(check(action)).isEqualTo(AuthorizationResult.allow(TempleRole.OWNER));
        verify(permissions, never()).findByTempleUuidAndRole(anyString(), any());
    }

    @Test
    void deniesOwnerOnlyActionsToOtherRolesEvenWhenEverythingIsGranted() {
        givenMember(TempleRole.MANAGER, TEMPLE);
        givenPermissions(TempleRole.MANAGER, permissionColumns());

        for (OperatorAction action : OperatorAction.values()) {
            AuthorizationResult result = check(action);
            if (action.ownerOnly()) {
                assertThat(result).isEqualTo(AuthorizationResult.deny(TempleRole.MANAGER, DenyReason.OWNER_ONLY));
            } else {
                assertThat(result).isEqualTo(AuthorizationResult.allow(TempleRole.MANAGER));
            }
        }
    }

    @Test
    void followsRolePermissionColumns() {
        givenMember(TempleRole.STAFF, TEMPLE);
        givenPermissions(TempleRole.STAFF, Set.of(OperatorAction.BOOKING_READ, OperatorAction.BOOKING_CANCEL));

        assertThat(check(OperatorAction.BOOKING_CANCEL)).isEqualTo(AuthorizationResult.allow(TempleRole.STAFF));
        assertThat(check(OperatorAction.PROGRAM_CREATE))
                .isEqualTo(AuthorizationResult.deny(TempleRole.STAFF, DenyReason.PERMISSION_DENIED));
    }

    @Test
    void deniesTraineeWritesEvenIfStoredAsGranted() {
        givenMember(TempleRole.TRAINEE, TEMPLE);
        givenPermissions(TempleRole.TRAINEE, permissionColumns());

        for (OperatorAction action : OperatorAction.values()) {
            AuthorizationResult result = check(action);
            if (action.ownerOnly()) {
                assertThat(result.reason()).isEqualTo(DenyReason.OWNER_ONLY);
            } else if (action.write()) {
                assertThat(result).isEqualTo(AuthorizationResult.deny(TempleRole.TRAINEE, DenyReason.PERMISSION_DENIED));
            } else {
                assertThat(result).isEqualTo(AuthorizationResult.allow(TempleRole.TRAINEE));
            }
        }
    }

    @Test
    void deniesWhenRolePermissionRowIsMissing() {
        givenMember(TempleRole.MANAGER, TEMPLE);

        assertThat(check(OperatorAction.PROGRAM_READ))
                .isEqualTo(AuthorizationResult.deny(TempleRole.MANAGER, DenyReason.PERMISSION_NOT_CONFIGURED));
    }

    @Test
    void returnsCurrentMembership() {
        givenMember(TempleRole.STAFF, TEMPLE);

        var membership = service.findMembership(OPERATOR);

        assertThat(membership.operatorUuid()).isEqualTo(OPERATOR);
        assertThat(membership.templeUuid()).isEqualTo(TEMPLE);
        assertThat(membership.role()).isEqualTo(TempleRole.STAFF);
    }

    @Test
    void reportsMissingMembership() {
        assertThatThrownBy(() -> service.findMembership(OPERATOR))
                .isInstanceOfSatisfying(ProfileException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.MEMBERSHIP_NOT_FOUND));
    }

    @Test
    void rolePermissionRejectsOwnerAndOwnerOnlyActions() {
        assertThatThrownBy(() -> new TempleRolePermission(TEMPLE, TempleRole.OWNER, Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TempleRolePermission(TEMPLE, TempleRole.MANAGER,
                Set.of(OperatorAction.STAFF_CREATE)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private AuthorizationResult check(OperatorAction action) {
        return service.check(OPERATOR, TEMPLE, action);
    }

    private void givenMember(TempleRole role, UUID templeUuid) {
        when(members.findByOperatorUuid(OPERATOR.toString()))
                .thenReturn(Optional.of(new TempleMember(OPERATOR, templeUuid, role)));
    }

    private void givenPermissions(TempleRole role, Set<OperatorAction> granted) {
        when(permissions.findByTempleUuidAndRole(TEMPLE.toString(), role))
                .thenReturn(Optional.of(new TempleRolePermission(TEMPLE, role, granted)));
    }

    private static Set<OperatorAction> permissionColumns() {
        Set<OperatorAction> columns = EnumSet.allOf(OperatorAction.class);
        columns.removeIf(OperatorAction::ownerOnly);
        return columns;
    }
}
