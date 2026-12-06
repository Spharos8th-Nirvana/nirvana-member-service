package com.nirvana.member.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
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
