package com.nirvana.member.controller;

import com.nirvana.member.dto.request.MyProfileUpdateRequest;
import com.nirvana.member.dto.request.NicknameAvailabilityRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.NicknameAvailabilityResponse;
import com.nirvana.member.dto.response.ProfileResponse;
import com.nirvana.member.service.UserProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class MyProfileController implements MyProfileApi {
    private final GatewayProfileAccess access;
    private final UserProfileService profiles;

    @Override
    @GetMapping("/api/v1/profiles/me")
    public ApiResponse<ProfileResponse> get(
            @RequestHeader(name = "X-Internal-Token", required = false) String token,
            @RequestHeader(name = "X-User-Id", required = false) String userId,
            @RequestHeader(name = "X-Account-Type", required = false) String accountType) {
        var profile = profiles.findActiveProfile(access.requireUser(token, userId, accountType));
        return ApiResponse.ok(new ProfileResponse(
                profile.userUuid(), profile.name(), profile.nickname(), profile.countryCode()));
    }

    @Override
    @PutMapping("/api/v1/profiles/me")
    public ApiResponse<ProfileResponse> update(
            @RequestHeader(name = "X-Internal-Token", required = false) String token,
            @RequestHeader(name = "X-User-Id", required = false) String userId,
            @RequestHeader(name = "X-Account-Type", required = false) String accountType,
            @Valid @RequestBody MyProfileUpdateRequest request) {
        var profile = profiles.updateMyProfile(access.requireUser(token, userId, accountType),
                request.name(), request.nickname(), request.normalizedCountryCode());
        return ApiResponse.ok(new ProfileResponse(
                profile.userUuid(), profile.name(), profile.nickname(), profile.countryCode()));
    }

    @Override
    @PostMapping("/api/v1/profiles/nickname-availability")
    public ApiResponse<NicknameAvailabilityResponse> checkNickname(
            @RequestHeader(name = "X-Internal-Token", required = false) String token,
            @RequestHeader(name = "X-User-Id", required = false) String userId,
            @RequestHeader(name = "X-Account-Type", required = false) String accountType,
            @Valid @RequestBody NicknameAvailabilityRequest request) {
        access.requireUser(token, userId, accountType);
        return ApiResponse.ok(new NicknameAvailabilityResponse(profiles.isNicknameAvailable(request.nickname())));
    }
}
