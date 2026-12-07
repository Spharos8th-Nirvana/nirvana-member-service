package com.nirvana.member.controller;

import com.nirvana.member.service.UserProfileService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class UserProfileController implements UserProfileApi {
    private final UserProfileService profiles;

    @Override
    @DeleteMapping("/internal/profiles/{userUuid}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void anonymize(@PathVariable("userUuid") UUID userUuid) {
        profiles.anonymize(userUuid);
    }
}
