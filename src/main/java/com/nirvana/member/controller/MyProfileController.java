package com.nirvana.member.controller;

import com.nirvana.internalauth.AccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;
import com.nirvana.internalauth.RequireAccountType;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequireAccountType(AccountType.USER)
@RequiredArgsConstructor
class MyProfileController implements MyProfileApi {
    private final UserProfileService profiles;

    @Override
    @GetMapping("/api/v1/profiles/me")
    public ApiResponse<ProfileResponse> get(
            @LoginAccount CurrentAccount account) {
        var profile = profiles.findActiveProfile(account.accountId());
        return ApiResponse.ok(new ProfileResponse(
                profile.userUuid(), profile.name(), profile.nickname(), profile.countryCode()));
    }

    @Override
    @PutMapping("/api/v1/profiles/me")
    public ApiResponse<ProfileResponse> update(
            @LoginAccount CurrentAccount account,
            @Valid @RequestBody MyProfileUpdateRequest request) {
        var profile = profiles.updateMyProfile(account.accountId(),
                request.name(), request.nickname(), request.normalizedCountryCode());
        return ApiResponse.ok(new ProfileResponse(
                profile.userUuid(), profile.name(), profile.nickname(), profile.countryCode()));
    }

    @Override
    @PostMapping("/api/v1/profiles/nickname-availability")
    public ApiResponse<NicknameAvailabilityResponse> checkNickname(
            @LoginAccount CurrentAccount account,
            @Valid @RequestBody NicknameAvailabilityRequest request) {
        return ApiResponse.ok(new NicknameAvailabilityResponse(profiles.isNicknameAvailable(request.nickname())));
    }
}
