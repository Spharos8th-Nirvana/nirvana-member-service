package com.nirvana.member.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.documentationConfiguration;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nirvana.member.domain.FavoriteTargetType;
import com.nirvana.member.domain.UserProfile;
import com.nirvana.member.repository.FavoriteRepository;
import com.nirvana.member.repository.UserProfileRepository;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.restdocs.RestDocumentationContextProvider;
import org.springframework.restdocs.RestDocumentationExtension;
import org.springframework.restdocs.templates.TemplateFormats;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = {
    "spring.kafka.listener.auto-startup=false",
    "member.access.auth-secret=example-service-token",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
            + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
            + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
})
@AutoConfigureMockMvc
@ExtendWith(RestDocumentationExtension.class)
class UserProfileApiTest {
    private static final UUID USER_UUID = UUID.fromString("74497355-d7cb-494f-8220-e9eb186c1e8c");
    private static final String PATH = "/internal/profiles/{userUuid}";
    private static final String MY_PROFILE_PATH = "/api/v1/profiles/me";
    private static final String NICKNAME_AVAILABILITY_PATH = "/api/v1/profiles/nickname-availability";
    private static final String GATEWAY_KEY_ID = "test-gateway";
    private static final RSAKey GATEWAY_KEY = gatewayKey();
    private static final String INTERNAL_NICKNAME_PATH = "/internal/profiles/{userUuid}/nickname";
    private static final String BODY = """
            {"name":"테스트 회원","nickname":"산책","countryCode":"kr"}
            """;
    private static final String FAVORITE_STATUS_PATH = "/api/v1/favorites/status";
    private static final UUID TEMPLE_UUID = UUID.fromString("61373043-9d01-4d6b-82e7-f2e460af20fe");
    private static final UUID OTHER_TEMPLE_UUID = UUID.fromString("3a55512b-2cfd-4d5e-afb1-2760581d6b7f");

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private MockMvc applicationMvc;

    @MockitoBean
    private UserProfileRepository profiles;

    @MockitoBean
    private FavoriteRepository favorites;

    @MockitoBean
    private PlatformTransactionManager transactionManager;

    private MockMvc mvc;

    @DynamicPropertySource
    static void configureGatewayKey(DynamicPropertyRegistry properties) throws JOSEException {
        String publicKey = Base64.getEncoder().encodeToString(GATEWAY_KEY.toRSAPublicKey().getEncoded());
        properties.add("member.access.gateway-key-id", () -> GATEWAY_KEY_ID);
        properties.add("member.access.gateway-public-key", () -> publicKey);
    }

    @BeforeEach
    void setUp(RestDocumentationContextProvider restDocumentation) {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(documentationConfiguration(restDocumentation).snippets()
                        .withTemplateFormat(TemplateFormats.markdown()))
                .build();
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    @Test
    void createsProfileAndNormalizesCountryCode() throws Exception {
        when(profiles.saveAndFlush(any(UserProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        submit(BODY)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.userUuid").value(USER_UUID.toString()))
                .andExpect(jsonPath("$.data.name").value("테스트 회원"))
                .andExpect(jsonPath("$.data.nickname").value("산책"))
                .andExpect(jsonPath("$.data.countryCode").value("KR"))
                .andDo(document("profiles/created"));
    }

    @Test
    void returnsFavoriteStatusInRequestOrderUsingOneScopedLookup() throws Exception {
        var ids = List.of(TEMPLE_UUID.toString(), OTHER_TEMPLE_UUID.toString());
        when(favorites.findFavoritedTargetUuids(USER_UUID.toString(), FavoriteTargetType.TEMPLE, ids))
                .thenReturn(List.of(TEMPLE_UUID.toString()));

        favoriteStatus("USER", "TEMPLE", String.join(",", ids))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].targetUuid").value(ids.get(0)))
                .andExpect(jsonPath("$.data.items[0].favorited").value(true))
                .andExpect(jsonPath("$.data.items[1].targetUuid").value(ids.get(1)))
                .andExpect(jsonPath("$.data.items[1].favorited").value(false));

        verify(favorites).findFavoritedTargetUuids(USER_UUID.toString(), FavoriteTargetType.TEMPLE, ids);
    }

    @Test
    void rejectsInvalidFavoriteStatusParameters() throws Exception {
        favoriteStatus("USER", "INVALID", TEMPLE_UUID.toString())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        favoriteStatus("USER", "TEMPLE", "invalid-uuid")
                .andExpect(status().isBadRequest());
        favoriteStatus("USER", "TEMPLE", "")
                .andExpect(status().isBadRequest());
        favoriteStatus("USER", "TEMPLE", String.join(",", Collections.nCopies(51, TEMPLE_UUID.toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("targetUuids"));

        verifyNoInteractions(favorites);
    }

    @Test
    void requiresGeneralMemberForFavoriteStatus() throws Exception {
        mvc.perform(get(FAVORITE_STATUS_PATH).param("targetType", "TEMPLE").param("targetUuids", TEMPLE_UUID.toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_INTERNAL_TOKEN"));
        favoriteStatus("OPERATOR", "TEMPLE", TEMPLE_UUID.toString())
                .andExpect(status().isForbidden());

        verifyNoInteractions(favorites);
    }

    @Test
    void documentsFavoriteStatusQueryParametersInOpenApi() throws Exception {
        String operation = "$.paths['/api/v1/favorites/status'].get";
        applicationMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'targetType')].in").value(contains("query")))
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'targetUuids')].in").value(contains("query")));
    }

    private ResultActions favoriteStatus(String accountType, String targetType, String targetUuids) throws Exception {
        return mvc.perform(get(FAVORITE_STATUS_PATH)
                .header("X-Internal-Token", signedToken(accountType, "member-service", Instant.now(), GATEWAY_KEY))
                .header("X-User-Id", USER_UUID.toString())
                .header("X-Account-Type", accountType)
                .param("targetType", targetType)
                .param("targetUuids", targetUuids));
    }

    @Test
    void rejectsMissingFields() throws Exception {
        var result = submit("{}")
                .andExpect(jsonPath("$.error.details[*].field", containsInAnyOrder("name", "nickname")))
                .andExpect(jsonPath("$.error.details[0].reason", not(blankOrNullString())))
                .andExpect(jsonPath("$.error.details[1].reason", not(blankOrNullString())));
        expectError(result, 400, "VALIDATION_FAILED", "validation-failed");
    }

    @Test
    void rejectsMalformedCountryCode() throws Exception {
        submit(BODY.replace("kr", "KOR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("countryCode"));
    }

    @Test
    void rejectsUnknownIsoCountryCodeBeforeCheckingConflicts() throws Exception {
        when(profiles.countActiveNickname("산책")).thenReturn(1L);

        var result = submit(BODY.replace("kr", "ZZ"))
                .andExpect(jsonPath("$.error.details[0].field").value("countryCode"))
                .andExpect(jsonPath("$.error.details[0].reason").value("국가 코드를 확인해주세요."));
        expectError(result, 400, "VALIDATION_FAILED", "invalid-country-code");
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        var result = submit("{").andExpect(jsonPath("$.error.details").doesNotExist());
        expectError(result, 400, "INVALID_REQUEST", "invalid-request");
    }

    @Test
    void rejectsMalformedUserUuid() throws Exception {
        mvc.perform(post(PATH, "invalid-uuid")
                        .header(UserProfileController.SERVICE_CREDENTIAL, "example-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.error.details").doesNotExist());
    }

    @Test
    void rejectsMissingServiceToken() throws Exception {
        expectError(mvc.perform(post(PATH, USER_UUID).contentType(MediaType.APPLICATION_JSON).content(BODY)),
                401, "AUTHENTICATION_REQUIRED", "authentication-required");
    }

    @Test
    void reportsExistingProfileWhenConcurrentInsertViolatesNicknameKey() throws Exception {
        var failedWrite = new SimpleTransactionStatus();
        var freshRead = new SimpleTransactionStatus();
        when(transactionManager.getTransaction(any())).thenReturn(failedWrite, freshRead);
        when(profiles.existsByUserUuid(USER_UUID.toString())).thenReturn(false, true);
        rejectInsertWithDuplicateNickname();

        expectError(submit(BODY), 409, "PROFILE_ALREADY_EXISTS", "profile-already-exists");

        var ordered = inOrder(transactionManager, profiles);
        ordered.verify(transactionManager).rollback(failedWrite);
        ordered.verify(transactionManager).getTransaction(
                argThat(definition ->
                        definition.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        ordered.verify(profiles).existsByUserUuid(USER_UUID.toString());
        ordered.verify(transactionManager).commit(freshRead);
    }

    @Test
    void reportsNicknameTakenWhenConcurrentInsertBelongsToAnotherProfile() throws Exception {
        rejectInsertWithDuplicateNickname();

        expectError(submit(BODY), 409, "NICKNAME_TAKEN", "nickname-taken");
    }

    @Test
    void reportsExistingProfileWhenInsertViolatesUuidKey() throws Exception {
        var duplicate = new SQLException(
                "Duplicate entry '" + USER_UUID + "' for key 'userProfiles.UK_userProfiles_userUuid'", "23000", 1062);
        when(profiles.saveAndFlush(any(UserProfile.class)))
                .thenThrow(new DataIntegrityViolationException("test duplicate UUID", duplicate));

        submit(BODY)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PROFILE_ALREADY_EXISTS"));
    }

    @Test
    void reportsUnexpectedStorageFailure() throws Exception {
        when(profiles.saveAndFlush(any(UserProfile.class)))
                .thenThrow(new DataIntegrityViolationException("test storage error"));

        expectError(submit(BODY), 500, "INTERNAL_ERROR", "internal-error");
    }

    @Test
    void exposesInterfaceDocumentationInOpenApi() throws Exception {
        String operation = "$.paths['/internal/profiles/{userUuid}'].post";

        applicationMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + ".summary").value("일반 회원 프로필 생성"))
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'X-Member-Service-Token')].required")
                        .value(contains(true)))
                .andExpect(jsonPath(operation + ".requestBody.required").value(true))
                .andExpect(jsonPath(operation + ".responses['201'].content['application/json']").exists())
                .andExpect(jsonPath(operation + ".responses['400'].description")
                        .value("VALIDATION_FAILED 또는 INVALID_REQUEST"))
                .andExpect(jsonPath(operation + ".responses['401']").exists())
                .andExpect(jsonPath(operation + ".responses['409'].description")
                        .value("PROFILE_ALREADY_EXISTS 또는 NICKNAME_TAKEN"))
                .andExpect(jsonPath(operation + ".responses['500']").exists());
    }

    private ResultActions submit(String body) throws Exception {
        return mvc.perform(post(PATH, USER_UUID)
                .header(UserProfileController.SERVICE_CREDENTIAL, "example-service-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void readsOwnActiveProfile() throws Exception {
        when(profiles.findByUserUuidAndDeletedAtIsNull(USER_UUID.toString()))
                .thenReturn(Optional.of(new UserProfile(USER_UUID, "테스트 회원", "산책", "KR")));

        queryMyProfile("USER", "member-service", Instant.now())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userUuid").value(USER_UUID.toString()))
                .andExpect(jsonPath("$.data.nickname").value("산책"));
    }

    @Test
    void exposesMyProfileOpenApi() throws Exception {
        applicationMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/profiles/me'].get.responses['404'].description")
                        .value("PROFILE_NOT_FOUND"));
    }

    @Test
    void reportsMissingActiveProfile() throws Exception {
        queryMyProfile("USER", "member-service", Instant.now())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PROFILE_NOT_FOUND"));
    }

    @Test
    void rejectsMissingGatewayToken() throws Exception {
        mvc.perform(get(MY_PROFILE_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_INTERNAL_TOKEN"));
    }

    @Test
    void rejectsExpiredAndMisdirectedGatewayTokens() throws Exception {
        queryMyProfile("USER", "member-service", Instant.now().minusSeconds(61))
                .andExpect(status().isUnauthorized());
        queryMyProfile("USER", "auth-service", Instant.now())
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsOperatorFromMemberProfile() throws Exception {
        queryMyProfile("OPERATOR", "member-service", Instant.now())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void rejectsForgedSignatureAndMismatchedIdentity() throws Exception {
        String token = signedToken("USER", "member-service", Instant.now(), gatewayKey());
        mvc.perform(get(MY_PROFILE_PATH)
                        .header("X-Internal-Token", token)
                        .header("X-User-Id", USER_UUID.toString())
                        .header("X-Account-Type", "USER"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get(MY_PROFILE_PATH)
                        .header("X-Internal-Token", signedToken("USER", "member-service", Instant.now(), GATEWAY_KEY))
                        .header("X-User-Id", UUID.randomUUID().toString())
                        .header("X-Account-Type", "USER"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void checksAvailabilityAfterTrimmingNickname() throws Exception {
        when(profiles.countActiveNickname("산책")).thenReturn(1L);

        checkNickname("USER", "  산책  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(false));
        checkNickname("USER", "  새닉네임  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true));
    }

    @Test
    void rejectsBlankAndTooLongNicknamesForAvailability() throws Exception {
        checkNickname("USER", "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("nickname"));
        checkNickname("USER", "가".repeat(31))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void requiresGeneralMemberForNicknameAvailability() throws Exception {
        mvc.perform(post(NICKNAME_AVAILABILITY_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"산책\"}"))
                .andExpect(status().isUnauthorized());
        checkNickname("OPERATOR", "산책")
                .andExpect(status().isForbidden());
    }

    @Test
    void exposesNicknameAvailabilityOpenApi() throws Exception {
        String operation = "$.paths['/api/v1/profiles/nickname-availability'].post";
        applicationMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + ".summary").value("닉네임 사용 가능 확인"))
                .andExpect(jsonPath(operation + ".requestBody.required").value(true));
    }

    private ResultActions checkNickname(String accountType, String nickname) throws Exception {
        return mvc.perform(post(NICKNAME_AVAILABILITY_PATH)
                .header("X-Internal-Token", signedToken(accountType, "member-service", Instant.now(), GATEWAY_KEY))
                .header("X-User-Id", USER_UUID.toString())
                .header("X-Account-Type", accountType)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nickname\":\"%s\"}".formatted(nickname)));
    }

    private ResultActions queryMyProfile(String accountType, String audience, Instant issuedAt) throws Exception {
        return mvc.perform(get(MY_PROFILE_PATH)
                .header("X-Internal-Token", signedToken(accountType, audience, issuedAt, GATEWAY_KEY))
                .header("X-User-Id", USER_UUID.toString())
                .header("X-Account-Type", accountType));
    }

    private static String signedToken(String accountType, String audience, Instant issuedAt,
            RSAKey key) throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .issuer("gateway")
                .audience(audience)
                .subject(USER_UUID.toString())
                .claim("accountType", accountType)
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(issuedAt.plusSeconds(60)))
                .build();
        var token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(GATEWAY_KEY_ID).build(), claims);
        token.sign(new RSASSASigner(key));
        return token.serialize();
    }

    private static RSAKey gatewayKey() {
        try {
            return new RSAKeyGenerator(2048).generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Cannot generate the test Gateway key", exception);
        }
    }

    @Test
    void returnsOnlyUuidAndNicknameWithoutServiceToken() throws Exception {
        when(profiles.findByUserUuidAndDeletedAtIsNull(USER_UUID.toString()))
                .thenReturn(Optional.of(new UserProfile(USER_UUID, "테스트 회원", "산책", "KR")));

        mvc.perform(get(INTERNAL_NICKNAME_PATH, USER_UUID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userUuid").value(USER_UUID.toString()))
                .andExpect(jsonPath("$.data.nickname").value("산책"))
                .andExpect(jsonPath("$.data.name").doesNotExist())
                .andExpect(jsonPath("$.data.countryCode").doesNotExist());
    }

    @Test
    void reportsMissingNicknameWhenNoActiveProfileExists() throws Exception {
        mvc.perform(get(INTERNAL_NICKNAME_PATH, USER_UUID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PROFILE_NOT_FOUND"));
    }

    @Test
    void rejectsMalformedUuidForInternalNickname() throws Exception {
        mvc.perform(get(INTERNAL_NICKNAME_PATH, "invalid-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    void documentsInternalNicknameEndpointInOpenApi() throws Exception {
        applicationMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/internal/profiles/{userUuid}/nickname'].get.responses['404'].description")
                        .value("PROFILE_NOT_FOUND"));
    }

    private void rejectInsertWithDuplicateNickname() {
        var duplicate = new SQLException(
                "Duplicate entry '산책' for key 'userProfiles.UK_userProfiles_nicknameActive'", "23000", 1062);
        when(profiles.saveAndFlush(any(UserProfile.class)))
                .thenThrow(new DataIntegrityViolationException("test duplicate nickname", duplicate));
    }

    private void expectError(ResultActions result, int statusCode, String errorCode, String snippet) throws Exception {
        result.andExpect(status().is(statusCode))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value(errorCode))
                .andDo(document("profiles/" + snippet));
    }
}
