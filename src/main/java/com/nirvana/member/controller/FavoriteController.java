package com.nirvana.member.controller;

import com.nirvana.member.dto.request.FavoriteStatusRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.FavoriteStatusResponse;
import com.nirvana.member.service.FavoriteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class FavoriteController implements FavoriteApi {
    private final GatewayProfileAccess access;
    private final FavoriteService favorites;

    @Override
    @GetMapping("/api/v1/favorites/status")
    public ApiResponse<FavoriteStatusResponse> getStatus(
            @RequestHeader(name = "X-Internal-Token", required = false) String token,
            @RequestHeader(name = "X-User-Id", required = false) String userId,
            @RequestHeader(name = "X-Account-Type", required = false) String accountType,
            @Valid @ModelAttribute FavoriteStatusRequest request) {
        var userUuid = access.requireUser(token, userId, accountType);
        var favorited = favorites.findFavoritedTargets(userUuid, request.targetType(), request.targetUuids());
        var items = request.targetUuids().stream()
                .map(targetUuid -> new FavoriteStatusResponse.Item(targetUuid, favorited.contains(targetUuid)))
                .toList();
        return ApiResponse.ok(new FavoriteStatusResponse(items));
    }
}
