package com.nirvana.member.controller;

import com.nirvana.member.dto.request.UserProfileLookupRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.UserProfileNameResponse;
import com.nirvana.member.service.UserProfileService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class UserProfileController implements UserProfileApi {
    private final UserProfileService profiles;

    @Override
    @PostMapping("/internal/profiles/lookup")
    public ApiResponse<List<UserProfileNameResponse>> lookup(@Valid @RequestBody UserProfileLookupRequest request) {
        return ApiResponse.ok(profiles.findNames(request.userUuids()));
    }

    @Override
    @DeleteMapping("/internal/profiles/{userUuid}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void anonymize(@PathVariable("userUuid") UUID userUuid) {
        profiles.anonymize(userUuid);
    }
}
