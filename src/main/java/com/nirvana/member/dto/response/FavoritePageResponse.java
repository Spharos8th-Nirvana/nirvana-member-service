package com.nirvana.member.dto.response;

import com.nirvana.member.domain.Favorite;
import java.util.List;
import org.springframework.data.domain.Page;

public record FavoritePageResponse(List<FavoriteResponse> items, int page, int size, long totalElements) {
    public static FavoritePageResponse from(Page<Favorite> page) {
        return new FavoritePageResponse(page.getContent().stream().map(FavoriteResponse::from).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements());
    }
}
