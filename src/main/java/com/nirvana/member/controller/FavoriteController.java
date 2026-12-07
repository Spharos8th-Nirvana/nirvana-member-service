package com.nirvana.member.controller;

import com.nirvana.internalauth.AccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;
import com.nirvana.internalauth.RequireAccountType;
import com.nirvana.member.dto.request.FavoriteStatusRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.FavoriteStatusResponse;
import com.nirvana.member.service.FavoriteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequireAccountType(AccountType.USER)
@RequiredArgsConstructor
class FavoriteController implements FavoriteApi {
    private final FavoriteService favorites;

    @Override
    @GetMapping("/api/v1/favorites/status")
    public ApiResponse<FavoriteStatusResponse> getStatus(
            @LoginAccount CurrentAccount account,
            @Valid @ModelAttribute FavoriteStatusRequest request) {
        var favorited = favorites.findFavoritedTargets(account.accountId(), request.targetType(), request.targetUuids());
        var items = request.targetUuids().stream()
                .map(targetUuid -> new FavoriteStatusResponse.Item(targetUuid, favorited.contains(targetUuid)))
                .toList();
        return ApiResponse.ok(new FavoriteStatusResponse(items));
    }
}
