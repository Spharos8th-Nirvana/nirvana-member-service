package com.nirvana.member.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nirvana.member.domain.Favorite;
import com.nirvana.member.domain.FavoriteTargetType;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootTest(properties = {
    "INTERNAL_TOKEN_SECRET=" + FavoriteApiTest.INTERNAL_TOKEN_SECRET,
    "spring.kafka.listener.auto-startup=false",
    "member.outbox.publishing-enabled=false",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
            + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
            + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
})
@AutoConfigureMockMvc
class FavoriteApiTest {
    static final String INTERNAL_TOKEN_SECRET = "test-internal-token-secret-0123456789";
    private static final String PATH = "/api/v1/favorites";
    private static final UUID USER = UUID.fromString("74497355-d7cb-494f-8220-e9eb186c1e8c");
    private static final UUID TEMPLE = UUID.fromString("61373043-9d01-4d6b-82e7-f2e460af20fe");
    private static final UUID OTHER_TEMPLE = UUID.fromString("7acfe764-82c3-4e72-973a-53877f2fbc16");
    private static final LocalDateTime ADDED_AT = LocalDateTime.of(2026, 12, 7, 3, 15);
    private static final String ADD_TEMPLE = """
            {"targetType":"TEMPLE","targetUuid":"61373043-9d01-4d6b-82e7-f2e460af20fe"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FavoriteRepository favorites;

    @MockitoBean
    private TempleMemberRepository members;

    @MockitoBean
    private TempleRolePermissionRepository permissions;

    @MockitoBean
    private UserProfileRepository profiles;

    @MockitoBean
    private ProcessedEventRepository processedEvents;

    @MockitoBean
    private OutboxEventRepository outboxEvents;

    @MockitoBean
    private PlatformTransactionManager transactionManager;

    @Test
    void createsFavoriteWith201() throws Exception {
        givenAdded(1);

        add(ADD_TEMPLE, "USER")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.targetType").value("TEMPLE"))
                .andExpect(jsonPath("$.data.targetUuid").value(TEMPLE.toString()))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-07T03:15:00Z"));
        verify(favorites).insertIfAbsent(eq(USER.toString()), eq("TEMPLE"), eq(TEMPLE.toString()), any());
    }

    @Test
    void returnsExistingFavoriteWith200WhenAlreadyAdded() throws Exception {
        givenAdded(0);

        add(ADD_TEMPLE, "USER")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-07T03:15:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"targetUuid\":\"61373043-9d01-4d6b-82e7-f2e460af20fe\"}",
            "{\"targetType\":\"TEMPLE\"}"
    })
    void rejectsMissingFields(String body) throws Exception {
        add(body, "USER")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(favorites);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"targetType\":\"REVIEW\",\"targetUuid\":\"61373043-9d01-4d6b-82e7-f2e460af20fe\"}",
            "{\"targetType\":\"TEMPLE\",\"targetUuid\":\"not-a-uuid\"}"
    })
    void rejectsUnreadableValues(String body) throws Exception {
        add(body, "USER")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
        verifyNoInteractions(favorites);
    }

    @Test
    void removesFavoriteEvenWhenAlreadyRemoved() throws Exception {
        when(favorites.deleteTarget(USER.toString(), FavoriteTargetType.PROGRAM, TEMPLE.toString())).thenReturn(1, 0);

        send(delete(PATH + "/{targetType}/{targetUuid}", "PROGRAM", TEMPLE), "USER")
                .andExpect(status().isNoContent());
        send(delete(PATH + "/{targetType}/{targetUuid}", "PROGRAM", TEMPLE), "USER")
                .andExpect(status().isNoContent());
    }

    @Test
    void listsFavoritesOfTabRecentFirst() throws Exception {
        var page = PageRequest.of(1, 2, Sort.by("createdAt", "id").descending());
        when(favorites.findAllByUserUuidAndTargetType(USER.toString(), FavoriteTargetType.TEMPLE, page))
                .thenReturn(new PageImpl<>(List.of(favorite(OTHER_TEMPLE, ADDED_AT.plusDays(1)), favorite(TEMPLE,
                        ADDED_AT)), page, 5));

        send(get(PATH).param("targetType", "TEMPLE").param("page", "1").param("size", "2"), "USER")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].targetType").value("TEMPLE"))
                .andExpect(jsonPath("$.data.items[0].targetUuid").value(OTHER_TEMPLE.toString()))
                .andExpect(jsonPath("$.data.items[0].createdAt").value("2026-12-08T03:15:00Z"))
                .andExpect(jsonPath("$.data.items[1].targetUuid").value(TEMPLE.toString()))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(5));
    }

    @Test
    void usesDefaultPageWhenOmitted() throws Exception {
        var page = PageRequest.of(0, 20, Sort.by("createdAt", "id").descending());
        when(favorites.findAllByUserUuidAndTargetType(USER.toString(), FavoriteTargetType.PROGRAM, page))
                .thenReturn(new PageImpl<>(List.of(), page, 0));

        send(get(PATH).param("targetType", "PROGRAM"), "USER")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.size").value(20));
    }

    @Test
    void validatesListQuery() throws Exception {
        send(get(PATH), "USER")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        send(get(PATH).param("targetType", "TEMPLE").param("page", "-1").param("size", "101"), "USER")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(favorites);
    }

    @Test
    void allowsOnlyLoggedInUsers() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(ADD_TEMPLE))
                .andExpect(status().isUnauthorized());
        add(ADD_TEMPLE, "OPERATOR").andExpect(status().isForbidden());
        send(get(PATH).param("targetType", "TEMPLE"), "ADMIN").andExpect(status().isForbidden());
        send(delete(PATH + "/{targetType}/{targetUuid}", "TEMPLE", TEMPLE), "OPERATOR")
                .andExpect(status().isForbidden());
        verifyNoInteractions(favorites);
    }

    private void givenAdded(int inserted) {
        when(favorites.insertIfAbsent(anyString(), anyString(), anyString(), any())).thenReturn(inserted);
        when(favorites.findByUserUuidAndTargetTypeAndTargetUuid(USER.toString(), FavoriteTargetType.TEMPLE,
                TEMPLE.toString())).thenReturn(Optional.of(favorite(TEMPLE, ADDED_AT)));
    }

    private static Favorite favorite(UUID target, LocalDateTime createdAt) {
        return new Favorite(USER, FavoriteTargetType.TEMPLE, target, createdAt);
    }

    private ResultActions add(String body, String accountType) throws Exception {
        return send(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body), accountType);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String accountType) throws Exception {
        return mvc.perform(request.header("X-Internal-Token", INTERNAL_TOKEN_SECRET)
                .header("X-User-Id", USER.toString()).header("X-Account-Type", accountType));
    }
}
