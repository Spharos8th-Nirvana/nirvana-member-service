package com.nirvana.member.dto.response;

import java.util.List;
import java.util.UUID;

public record FavoriteStatusResponse(List<Item> items) {
    public record Item(UUID targetUuid, boolean favorited) {
    }
}
