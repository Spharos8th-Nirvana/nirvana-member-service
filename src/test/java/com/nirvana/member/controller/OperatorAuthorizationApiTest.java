package com.nirvana.member.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootTest(properties = {
    "INTERNAL_TOKEN_SECRET=" + OperatorAuthorizationApiTest.INTERNAL_TOKEN_SECRET,
    "spring.kafka.listener.auto-startup=false",
    "member.outbox.publishing-enabled=false",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
            + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
            + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
})
@AutoConfigureMockMvc
class OperatorAuthorizationApiTest {
    static final String INTERNAL_TOKEN_SECRET = "test-internal-token-secret-0123456789";
    private static final String STAFF_PATH = "/api/v1/temple-staff/{templeUuid}";
    private static final UUID EMPLOYEE = UUID.fromString("5ab7bb80-9c04-4851-8a68-148b699da4bd");
    private static final UUID OTHER_TEMPLE = UUID.fromString("7acfe764-82c3-4e72-973a-53877f2fbc16");

    private static final String CHECK_PATH = "/internal/operator-authorizations/check";
    private static final String MEMBERSHIP_PATH = "/internal/operators/{operatorUuid}/membership";
    private static final UUID OPERATOR = UUID.fromString("5f0c7d2e-8a51-4c3e-9d0b-2a6f1e4b7c90");
    private static final UUID TEMPLE = UUID.fromString("61373043-9d01-4d6b-82e7-f2e460af20fe");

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
    void listsOnlyRequestedTempleStaffWithStablePaging() throws Exception {
        givenMember(TempleRole.OWNER);
        var page = PageRequest.of(1, 2, Sort.by("createdAt", "id").descending());
        when(members.findAllByTempleUuidAndRoleNot(TEMPLE.toString(), TempleRole.OWNER, page))
                .thenReturn(new PageImpl<>(List.of(employee()), page, 3));

        staffGet(STAFF_PATH, TEMPLE, "OPERATOR", null, "1", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].operatorUuid").value(EMPLOYEE.toString()))
                .andExpect(jsonPath("$.data.items[0].templeUuid").value(TEMPLE.toString()))
                .andExpect(jsonPath("$.data.items[0].role").value("STAFF"))
                .andExpect(jsonPath("$.data.items[0].createdAt").value("2026-12-02T04:30:00Z"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void returnsScopedStaffDetailOrNotFound() throws Exception {
        givenMember(TempleRole.OWNER);
        when(members.findByTempleUuidAndOperatorUuidAndRoleNot(
                TEMPLE.toString(), EMPLOYEE.toString(), TempleRole.OWNER)).thenReturn(Optional.of(employee()));

        staffGet(STAFF_PATH + "/{operatorUuid}", TEMPLE, "OPERATOR", EMPLOYEE, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operatorUuid").value(EMPLOYEE.toString()));
        staffGet(STAFF_PATH + "/{operatorUuid}", TEMPLE, "OPERATOR", OPERATOR, null, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("STAFF_NOT_FOUND"));
    }

    @Test
    void deniesStaffReadsWithoutCurrentTempleOwnership() throws Exception {
        givenMember(TempleRole.OWNER);
        staffGet(STAFF_PATH, OTHER_TEMPLE, "OPERATOR", null, null, null)
                .andExpect(status().isForbidden());
        givenMember(TempleRole.MANAGER);
        staffGet(STAFF_PATH + "/{operatorUuid}", TEMPLE, "OPERATOR", EMPLOYEE, null, null)
                .andExpect(status().isForbidden());
    }

    @Test
    void validatesGatewayIdentityAndPage() throws Exception {
        mvc.perform(get(STAFF_PATH, TEMPLE)).andExpect(status().isUnauthorized());
        staffGet(STAFF_PATH, TEMPLE, "USER", null, null, null)
                .andExpect(status().isForbidden());
        staffGet(STAFF_PATH, TEMPLE, "OPERATOR", null, "-1", "101")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        staffGet(STAFF_PATH, TEMPLE, "OPERATOR", null, "2147483647", "20")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(members);
    }

    private ResultActions staffGet(String path, UUID temple, String type, UUID employeeUuid,
                                   String page, String size) throws Exception {
        var request = employeeUuid == null ? get(path, temple) : get(path, temple, employeeUuid);
        if (page != null) {
            request.param("page", page).param("size", size);
        }
        return mvc.perform(request.header("X-Internal-Token", INTERNAL_TOKEN_SECRET)
                .header("X-User-Id", OPERATOR.toString()).header("X-Account-Type", type));
    }

    private static TempleMember employee() {
        var member = new TempleMember(EMPLOYEE, TEMPLE, TempleRole.STAFF);
        setField(member, "createdAt", LocalDateTime.of(2026, 12, 2, 4, 30));
        return member;
    }

    @Test
    void allowsGrantedActionWithoutHeaders() throws Exception {
        givenMember(TempleRole.STAFF);
        when(permissions.findByTempleUuidAndRole(TEMPLE.toString(), TempleRole.STAFF))
                .thenReturn(Optional.of(new TempleRolePermission(TEMPLE, TempleRole.STAFF,
                        Set.of(OperatorAction.BOOKING_CANCEL))));

        check("bookingCancel")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allowed").value(true))
                .andExpect(jsonPath("$.data.role").value("STAFF"))
                .andExpect(jsonPath("$.data.reason").isEmpty());
    }

    @Test
    void reportsDenialAsOkWithReason() throws Exception {
        givenMember(TempleRole.MANAGER);

        check("staffCreate")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowed").value(false))
                .andExpect(jsonPath("$.data.role").value("MANAGER"))
                .andExpect(jsonPath("$.data.reason").value("OWNER_ONLY"));
        check("programRead")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowed").value(false))
                .andExpect(jsonPath("$.data.reason").value("PERMISSION_NOT_CONFIGURED"));
    }

    @Test
    void reportsNonMemberDenial() throws Exception {
        check("programRead")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowed").value(false))
                .andExpect(jsonPath("$.data.role").isEmpty())
                .andExpect(jsonPath("$.data.reason").value("NOT_MEMBER"));
    }

    @Test
    void rejectsUnknownActionAndMissingFields() throws Exception {
        check("deleteEverything")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
        mvc.perform(post(CHECK_PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operatorUuid\":\"%s\",\"action\":\"programRead\"}".formatted(OPERATOR)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("templeUuid"));
        verifyNoInteractions(members);
    }

    @Test
    void returnsMembershipWithoutHeaders() throws Exception {
        givenMember(TempleRole.OWNER);

        mvc.perform(get(MEMBERSHIP_PATH, OPERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operatorUuid").value(OPERATOR.toString()))
                .andExpect(jsonPath("$.data.templeUuid").value(TEMPLE.toString()))
                .andExpect(jsonPath("$.data.role").value("OWNER"));
    }

    @Test
    void reportsMissingMembershipAndMalformedUuid() throws Exception {
        mvc.perform(get(MEMBERSHIP_PATH, OPERATOR))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MEMBERSHIP_NOT_FOUND"));
        mvc.perform(get(MEMBERSHIP_PATH, "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    void documentsInternalApisInOpenApi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/internal/operator-authorizations/check'].post.summary")
                        .value("운영자 업무 권한 확인"))
                .andExpect(jsonPath("$.paths['/internal/operators/{operatorUuid}/membership'].get.responses['404']"
                        + ".description").value("MEMBERSHIP_NOT_FOUND"));
    }

    private void givenMember(TempleRole role) {
        when(members.findByOperatorUuid(OPERATOR.toString()))
                .thenReturn(Optional.of(new TempleMember(OPERATOR, TEMPLE, role)));
    }

    private ResultActions check(String action) throws Exception {
        return mvc.perform(post(CHECK_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"operatorUuid\":\"%s\",\"templeUuid\":\"%s\",\"action\":\"%s\"}"
                        .formatted(OPERATOR, TEMPLE, action)));
    }
}
