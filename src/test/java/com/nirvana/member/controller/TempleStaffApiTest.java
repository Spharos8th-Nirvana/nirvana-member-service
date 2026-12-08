package com.nirvana.member.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.service.StaffAccountGateway;
import com.nirvana.member.repository.FavoriteRepository;
import com.nirvana.member.repository.OutboxEventRepository;
import com.nirvana.member.repository.ProcessedEventRepository;
import com.nirvana.member.repository.TempleMemberRepository;
import com.nirvana.member.repository.TempleRolePermissionRepository;
import com.nirvana.member.repository.UserProfileRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootTest(properties = {
    "INTERNAL_TOKEN_SECRET=" + TempleStaffApiTest.INTERNAL_TOKEN_SECRET,
    "spring.kafka.listener.auto-startup=false",
    "member.outbox.publishing-enabled=false",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
            + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
            + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
})
@AutoConfigureMockMvc
class TempleStaffApiTest {
    static final String INTERNAL_TOKEN_SECRET = "test-internal-token-secret-0123456789";
    private static final String STAFF_PATH = "/api/v1/temple-staff/{templeUuid}";
    private static final UUID OWNER = UUID.fromString("5f0c7d2e-8a51-4c3e-9d0b-2a6f1e4b7c90");
    private static final UUID EMPLOYEE = UUID.fromString("5ab7bb80-9c04-4851-8a68-148b699da4bd");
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

    @MockitoBean
    private StaffAccountGateway staffAccounts;

    private static final UUID NEW_STAFF = UUID.fromString("0b9f4a8e-3c1d-4e7f-a2b6-9d8c7e6f5a41");
    private static final String CREATE_BODY = "{\"email\":\"staff@temple.kr\",\"password\":\"Temple!2026\",\"name\":\"김직원\"}";

    @Test
    void listsRequestedTempleStaffExceptOwnerWithStablePaging() throws Exception {
        givenRequester(TempleRole.OWNER);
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
    void usesDefaultPageWhenOmitted() throws Exception {
        givenRequester(TempleRole.OWNER);
        var page = PageRequest.of(0, 20, Sort.by("createdAt", "id").descending());
        when(members.findAllByTempleUuidAndRoleNot(TEMPLE.toString(), TempleRole.OWNER, page))
                .thenReturn(new PageImpl<>(List.of(), page, 0));

        staffGet(STAFF_PATH, TEMPLE, "OPERATOR", null, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void returnsScopedStaffDetailOrNotFound() throws Exception {
        givenRequester(TempleRole.OWNER);
        when(members.findByTempleUuidAndOperatorUuidAndRoleNot(
                TEMPLE.toString(), EMPLOYEE.toString(), TempleRole.OWNER)).thenReturn(Optional.of(employee()));

        staffGet(STAFF_PATH + "/{operatorUuid}", TEMPLE, "OPERATOR", EMPLOYEE, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operatorUuid").value(EMPLOYEE.toString()))
                .andExpect(jsonPath("$.data.role").value("STAFF"));
        // OWNER 본인은 직원 목록·상세 대상이 아니다
        staffGet(STAFF_PATH + "/{operatorUuid}", TEMPLE, "OPERATOR", OWNER, null, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("STAFF_NOT_FOUND"));
    }

    @Test
    void deniesStaffReadsWithoutCurrentTempleOwnership() throws Exception {
        givenRequester(TempleRole.OWNER);
        staffGet(STAFF_PATH, OTHER_TEMPLE, "OPERATOR", null, null, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        givenRequester(TempleRole.MANAGER);
        staffGet(STAFF_PATH + "/{operatorUuid}", TEMPLE, "OPERATOR", EMPLOYEE, null, null)
                .andExpect(status().isForbidden());

        when(members.findByOperatorUuid(OWNER.toString())).thenReturn(Optional.empty());
        staffGet(STAFF_PATH, TEMPLE, "OPERATOR", null, null, null)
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

    @Test
    void createsTraineeStaffThroughAuth() throws Exception {
        givenRequester(TempleRole.OWNER);
        when(staffAccounts.create(anyString(), eq("staff@temple.kr"), eq("Temple!2026"), eq("김직원"))).thenReturn(NEW_STAFF);
        when(members.findByOperatorUuid(NEW_STAFF.toString())).thenReturn(Optional.empty());
        when(members.saveAndFlush(any(TempleMember.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var keys = new java.util.ArrayList<String>();
        for (int i = 0; i < 2; i++) {
            send(post(STAFF_PATH, TEMPLE).header("Idempotency-Key", "retry-1")
                    .contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.operatorUuid").value(NEW_STAFF.toString()))
                    .andExpect(jsonPath("$.data.templeUuid").value(TEMPLE.toString()))
                    .andExpect(jsonPath("$.data.role").value("TRAINEE"))
                    .andExpect(jsonPath("$.data.password").doesNotExist());
        }
        var captor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(staffAccounts, org.mockito.Mockito.times(2)).create(captor.capture(), anyString(), anyString(), anyString());
        keys.addAll(captor.getAllValues());
        // 같은 키는 사찰과 묶어 같은 Auth 키(64자 해시)가 된다
        org.assertj.core.api.Assertions.assertThat(keys.get(0)).hasSize(64).isEqualTo(keys.get(1));
    }

    @Test
    void returnsExistingMembershipOnRetryAndRejectsOtherTemple() throws Exception {
        givenRequester(TempleRole.OWNER);
        when(staffAccounts.create(anyString(), anyString(), anyString(), anyString())).thenReturn(NEW_STAFF);
        when(members.findByOperatorUuid(NEW_STAFF.toString()))
                .thenReturn(Optional.of(new TempleMember(NEW_STAFF, TEMPLE, TempleRole.STAFF)));
        send(post(STAFF_PATH, TEMPLE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("STAFF"));

        when(members.findByOperatorUuid(NEW_STAFF.toString()))
                .thenReturn(Optional.of(new TempleMember(NEW_STAFF, OTHER_TEMPLE, TempleRole.STAFF)));
        send(post(STAFF_PATH, TEMPLE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STAFF_ALREADY_ASSIGNED"));
        verify(staffAccounts, never()).delete(any());
    }

    @Test
    void passesAuthErrorsAndCompensatesFailedMembership() throws Exception {
        givenRequester(TempleRole.OWNER);
        when(staffAccounts.create(anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new ProfileException(ErrorCode.EMAIL_ALREADY_USED));
        send(post(STAFF_PATH, TEMPLE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("EMAIL_ALREADY_USED"));

        org.mockito.Mockito.reset(staffAccounts);
        when(staffAccounts.create(anyString(), anyString(), anyString(), anyString())).thenReturn(NEW_STAFF);
        when(members.findByOperatorUuid(NEW_STAFF.toString())).thenReturn(Optional.empty());
        when(members.saveAndFlush(any(TempleMember.class))).thenThrow(new IllegalStateException("db down"));
        send(post(STAFF_PATH, TEMPLE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isInternalServerError());
        verify(staffAccounts).delete(NEW_STAFF);
    }

    @Test
    void validatesStaffCreation() throws Exception {
        givenRequester(TempleRole.OWNER);
        send(post(STAFF_PATH, TEMPLE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        send(post(STAFF_PATH, TEMPLE).header("Idempotency-Key", "k".repeat(101))
                .contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));

        givenRequester(TempleRole.MANAGER);
        send(post(STAFF_PATH, TEMPLE).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(staffAccounts);
    }

    @Test
    void requiresValidStaffName() throws Exception {
        givenRequester(TempleRole.OWNER);
        send(post(STAFF_PATH, TEMPLE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"staff@temple.kr\",\"password\":\"Temple!2026\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("name"));
        send(post(STAFF_PATH, TEMPLE).contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_BODY.replace("김직원", "직원1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].reason").value("이름 형식을 확인해주세요."));
        verifyNoInteractions(staffAccounts);
    }

    @Test
    void changesStaffRoleExceptOwner() throws Exception {
        givenRequester(TempleRole.OWNER);
        var staff = employee();
        when(members.findByTempleUuidAndOperatorUuidAndRoleNot(
                TEMPLE.toString(), EMPLOYEE.toString(), TempleRole.OWNER)).thenReturn(Optional.of(staff));

        send(patch(STAFF_PATH + "/{operatorUuid}/role", TEMPLE, EMPLOYEE)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operatorUuid").value(EMPLOYEE.toString()))
                .andExpect(jsonPath("$.data.templeUuid").value(TEMPLE.toString()))
                .andExpect(jsonPath("$.data.role").value("MANAGER"));
        verify(members).save(staff);

        for (String role : new String[] {"OWNER", "ADMIN", ""}) {
            send(patch(STAFF_PATH + "/{operatorUuid}/role", TEMPLE, EMPLOYEE)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"" + role + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        }
        send(patch(STAFF_PATH + "/{operatorUuid}/role", TEMPLE, OWNER)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"STAFF\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("STAFF_NOT_FOUND"));
        send(patch(STAFF_PATH + "/{operatorUuid}/role", OTHER_TEMPLE, EMPLOYEE)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"STAFF\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void removesStaffAccountThenMembership() throws Exception {
        givenRequester(TempleRole.OWNER);
        var staff = employee();
        when(members.findByTempleUuidAndOperatorUuidAndRoleNot(
                TEMPLE.toString(), EMPLOYEE.toString(), TempleRole.OWNER)).thenReturn(Optional.of(staff));

        send(delete(STAFF_PATH + "/{operatorUuid}", TEMPLE, EMPLOYEE)).andExpect(status().isNoContent());
        var order = org.mockito.Mockito.inOrder(staffAccounts, members);
        order.verify(staffAccounts).delete(EMPLOYEE);
        order.verify(members).delete(staff);

        send(delete(STAFF_PATH + "/{operatorUuid}", TEMPLE, OWNER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("STAFF_NOT_FOUND"));
    }

    @Test
    void keepsMembershipWhenAuthDeletionFails() throws Exception {
        givenRequester(TempleRole.OWNER);
        when(members.findByTempleUuidAndOperatorUuidAndRoleNot(
                TEMPLE.toString(), EMPLOYEE.toString(), TempleRole.OWNER)).thenReturn(Optional.of(employee()));
        doThrow(new ProfileException(ErrorCode.SERVICE_UNAVAILABLE)).when(staffAccounts).delete(EMPLOYEE);

        send(delete(STAFF_PATH + "/{operatorUuid}", TEMPLE, EMPLOYEE))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("SERVICE_UNAVAILABLE"));
        verify(members, never()).delete(any());

        givenRequester(TempleRole.STAFF);
        send(delete(STAFF_PATH + "/{operatorUuid}", TEMPLE, EMPLOYEE)).andExpect(status().isForbidden());
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("X-Internal-Token", INTERNAL_TOKEN_SECRET)
                .header("X-User-Id", OWNER.toString()).header("X-Account-Type", "OPERATOR"));
    }

    private void givenRequester(TempleRole role) {
        when(members.findByOperatorUuid(OWNER.toString()))
                .thenReturn(Optional.of(new TempleMember(OWNER, TEMPLE, role)));
    }

    private ResultActions staffGet(String path, UUID temple, String type, UUID operatorUuid,
                                   String page, String size) throws Exception {
        var request = operatorUuid == null ? get(path, temple) : get(path, temple, operatorUuid);
        if (page != null) {
            request.param("page", page).param("size", size);
        }
        return mvc.perform(request.header("X-Internal-Token", INTERNAL_TOKEN_SECRET)
                .header("X-User-Id", OWNER.toString()).header("X-Account-Type", type));
    }

    private static TempleMember employee() {
        var member = new TempleMember(EMPLOYEE, TEMPLE, TempleRole.STAFF);
        setField(member, "createdAt", LocalDateTime.of(2026, 12, 2, 4, 30));
        return member;
    }
}
