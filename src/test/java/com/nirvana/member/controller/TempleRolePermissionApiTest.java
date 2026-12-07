package com.nirvana.member.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nirvana.member.domain.OperatorAction;
import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.domain.TempleRolePermission;
import com.nirvana.member.repository.FavoriteRepository;
import com.nirvana.member.repository.OutboxEventRepository;
import com.nirvana.member.repository.ProcessedEventRepository;
import com.nirvana.member.repository.TempleMemberRepository;
import com.nirvana.member.repository.TempleRolePermissionRepository;
import com.nirvana.member.repository.UserProfileRepository;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootTest(properties = {
    "INTERNAL_TOKEN_SECRET=" + TempleRolePermissionApiTest.INTERNAL_TOKEN_SECRET,
    "spring.kafka.listener.auto-startup=false",
    "member.outbox.publishing-enabled=false",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
            + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
            + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
})
@AutoConfigureMockMvc
class TempleRolePermissionApiTest {
    static final String INTERNAL_TOKEN_SECRET = "test-internal-token-secret-0123456789";
    private static final String PATH = "/api/v1/temple-staff/{templeUuid}/role-permissions";
    private static final UUID OWNER = UUID.fromString("5f0c7d2e-8a51-4c3e-9d0b-2a6f1e4b7c90");
    private static final UUID STAFF_MEMBER = UUID.fromString("5ab7bb80-9c04-4851-8a68-148b699da4bd");
    private static final UUID TEMPLE = UUID.fromString("61373043-9d01-4d6b-82e7-f2e460af20fe");
    private static final UUID OTHER_TEMPLE = UUID.fromString("7acfe764-82c3-4e72-973a-53877f2fbc16");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TempleMemberRepository members;

    @MockitoBean
    private TempleRolePermissionRepository permissions;

    @MockitoBean
    private UserProfileRepository profiles;

    @MockitoBean
    private FavoriteRepository favorites;

    @MockitoBean
    private ProcessedEventRepository processedEvents;

    @MockitoBean
    private OutboxEventRepository outboxEvents;

    @MockitoBean
    private PlatformTransactionManager transactionManager;

    @Test
    void listsRolePermissionsInRoleOrderWithAllPermissionColumns() throws Exception {
        givenRequester(OWNER, TempleRole.OWNER);
        when(permissions.findAllByTempleUuid(TEMPLE.toString())).thenReturn(List.of(
                setting(TempleRole.TRAINEE, OperatorAction.TEMPLE_READ),
                setting(TempleRole.MANAGER, OperatorAction.TEMPLE_READ, OperatorAction.PROGRAM_CREATE),
                setting(TempleRole.STAFF, OperatorAction.TEMPLE_READ)));

        send(get(PATH, TEMPLE), "OPERATOR")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(3))
                .andExpect(jsonPath("$.data.items[0].role").value("MANAGER"))
                .andExpect(jsonPath("$.data.items[0].permissions.programCreate").value(true))
                .andExpect(jsonPath("$.data.items[0].permissions.noticeManage").value(false))
                .andExpect(jsonPath("$.data.items[0].permissions.length()").value(19))
                .andExpect(jsonPath("$.data.items[0].permissions.staffCreate").doesNotExist())
                .andExpect(jsonPath("$.data.items[1].role").value("STAFF"))
                .andExpect(jsonPath("$.data.items[2].role").value("TRAINEE"));
    }

    @Test
    void omitsRolesWithoutPermissionRow() throws Exception {
        givenRequester(OWNER, TempleRole.OWNER);
        when(permissions.findAllByTempleUuid(TEMPLE.toString())).thenReturn(List.of());

        send(get(PATH, TEMPLE), "OPERATOR")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void changesOnlySentPermissionsAndAppliesToNextAuthorizationCheck() throws Exception {
        givenRequester(OWNER, TempleRole.OWNER);
        var staff = setting(TempleRole.STAFF, OperatorAction.TEMPLE_READ, OperatorAction.BOOKING_CANCEL);
        when(permissions.lockByTempleUuidAndRole(TEMPLE.toString(), TempleRole.STAFF)).thenReturn(Optional.of(staff));

        update("STAFF", "{\"permissions\":{\"programUpdate\":true,\"bookingCancel\":false}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("STAFF"))
                .andExpect(jsonPath("$.data.permissions.programUpdate").value(true))
                .andExpect(jsonPath("$.data.permissions.bookingCancel").value(false))
                .andExpect(jsonPath("$.data.permissions.templeRead").value(true))
                .andExpect(jsonPath("$.data.permissions.length()").value(19));

        // 권한 확인은 매번 DB 값을 읽으므로 바뀐 값이 다음 요청부터 적용된다 (MEM-30)
        givenRequester(STAFF_MEMBER, TempleRole.STAFF);
        when(permissions.findByTempleUuidAndRole(TEMPLE.toString(), TempleRole.STAFF)).thenReturn(Optional.of(staff));
        authorizationCheck("programUpdate").andExpect(jsonPath("$.data.allowed").value(true));
        authorizationCheck("bookingCancel").andExpect(jsonPath("$.data.allowed").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRAINEE", "OWNER", "ADMIN", "manager"})
    void rejectsRolesOtherThanManagerAndStaff(String role) throws Exception {
        givenRequester(OWNER, TempleRole.OWNER);

        update(role, "{\"permissions\":{\"templeRead\":true}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        verify(permissions, never()).lockByTempleUuidAndRole(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"permissions\":{}}",
            "{}",
            "{\"permissions\":{\"staffCreate\":true}}",
            "{\"permissions\":{\"unknownPermission\":true}}",
            "{\"permissions\":{\"templeRead\":null}}"
    })
    void rejectsInvalidPermissionBody(String body) throws Exception {
        givenRequester(OWNER, TempleRole.OWNER);

        update("MANAGER", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(permissions);
    }

    @Test
    void returnsNotFoundWhenPermissionRowIsMissing() throws Exception {
        givenRequester(OWNER, TempleRole.OWNER);
        when(permissions.lockByTempleUuidAndRole(TEMPLE.toString(), TempleRole.MANAGER)).thenReturn(Optional.empty());

        update("MANAGER", "{\"permissions\":{\"templeRead\":true}}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("ROLE_PERMISSION_NOT_FOUND"));
    }

    @Test
    void allowsOnlyCurrentOwnerOfTheTemple() throws Exception {
        givenRequester(OWNER, TempleRole.MANAGER);
        send(get(PATH, TEMPLE), "OPERATOR").andExpect(status().isForbidden());
        update("STAFF", "{\"permissions\":{\"templeRead\":true}}").andExpect(status().isForbidden());

        givenRequester(OWNER, TempleRole.OWNER);
        send(get(PATH, OTHER_TEMPLE), "OPERATOR")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        send(get(PATH, TEMPLE), "USER").andExpect(status().isForbidden());
        mvc.perform(get(PATH, TEMPLE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(permissions);
    }

    private void givenRequester(UUID operator, TempleRole role) {
        when(members.findByOperatorUuid(operator.toString()))
                .thenReturn(Optional.of(new TempleMember(operator, TEMPLE, role)));
    }

    private static TempleRolePermission setting(TempleRole role, OperatorAction... granted) {
        Set<OperatorAction> actions = granted.length == 0
                ? Set.of() : EnumSet.of(granted[0], granted);
        return new TempleRolePermission(TEMPLE, role, actions);
    }

    private ResultActions update(String role, String body) throws Exception {
        return send(patch(PATH + "/{role}", TEMPLE, role).contentType(MediaType.APPLICATION_JSON).content(body),
                "OPERATOR");
    }

    private ResultActions authorizationCheck(String action) throws Exception {
        return mvc.perform(post("/internal/operator-authorizations/check")
                .header("X-Internal-Token", INTERNAL_TOKEN_SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"operatorUuid\":\"%s\",\"templeUuid\":\"%s\",\"action\":\"%s\"}"
                        .formatted(STAFF_MEMBER, TEMPLE, action)));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String accountType) throws Exception {
        return mvc.perform(request.header("X-Internal-Token", INTERNAL_TOKEN_SECRET)
                .header("X-User-Id", OWNER.toString()).header("X-Account-Type", accountType));
    }
}
