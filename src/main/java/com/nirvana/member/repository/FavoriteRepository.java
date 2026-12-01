package com.nirvana.member.repository;

import com.nirvana.member.domain.Favorite;
import com.nirvana.member.domain.FavoriteTargetType;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface FavoriteRepository extends Repository<Favorite, Long> {
    @Query("""
            select favorite.targetUuid
            from Favorite favorite
            where favorite.userUuid = :userUuid
                and favorite.targetType = :targetType
                and favorite.targetUuid in :targetUuids
            """)
    List<String> findFavoritedTargetUuids(
            @Param("userUuid") String userUuid,
            @Param("targetType") FavoriteTargetType targetType,
            @Param("targetUuids") List<String> targetUuids);
}
