package com.nirvana.member.controller;

import com.nirvana.internalauth.AccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;
import com.nirvana.internalauth.RequireAccountType;
import com.nirvana.member.domain.FavoriteTargetType;
import com.nirvana.member.dto.request.FavoritePageRequest;
import com.nirvana.member.dto.request.FavoriteRequest;
import com.nirvana.member.dto.request.FavoriteStatusRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.FavoritePageResponse;
import com.nirvana.member.dto.response.FavoriteResponse;
import com.nirvana.member.dto.response.FavoriteStatusResponse;
import com.nirvana.member.service.FavoriteService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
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

    @Override
    @PostMapping("/api/v1/favorites")
    public ResponseEntity<ApiResponse<FavoriteResponse>> add(
            @LoginAccount CurrentAccount account,
            @Valid @RequestBody FavoriteRequest request) {
        var result = favorites.add(account.accountId(), request.targetType(), request.targetUuid());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ApiResponse.ok(FavoriteResponse.from(result.favorite())));
    }

    @Override
    @DeleteMapping("/api/v1/favorites/{targetType}/{targetUuid}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(
            @LoginAccount CurrentAccount account,
            @PathVariable("targetType") FavoriteTargetType targetType,
            @PathVariable("targetUuid") UUID targetUuid) {
        favorites.remove(account.accountId(), targetType, targetUuid);
    }

    @Override
    @GetMapping("/api/v1/favorites")
    public ApiResponse<FavoritePageResponse> list(
            @LoginAccount CurrentAccount account,
            @Valid @ModelAttribute FavoritePageRequest request) {
        return ApiResponse.ok(FavoritePageResponse.from(
                favorites.list(account.accountId(), request.targetType(), request.page(), request.size())));
    }
}
