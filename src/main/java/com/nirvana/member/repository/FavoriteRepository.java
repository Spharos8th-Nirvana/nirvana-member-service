package com.nirvana.member.repository;

import com.nirvana.member.domain.Favorite;
import com.nirvana.member.domain.FavoriteTargetType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * 즐겨찾기를 원자적으로 추가한다. 새로 추가하면 1, 이미 있으면 0을 돌려준다.
     * 같은 대상을 동시에 추가해도 고유 제약(userUuid, targetType, targetUuid)으로 한 행만 남는다.
     */
    @Modifying
    @Query(value = """
            insert ignore into favorites (userUuid, targetType, targetUuid, createdAt)
            values (:userUuid, :targetType, :targetUuid, :createdAt)
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userUuid") String userUuid, @Param("targetType") String targetType,
                       @Param("targetUuid") String targetUuid, @Param("createdAt") LocalDateTime createdAt);

    Optional<Favorite> findByUserUuidAndTargetTypeAndTargetUuid(
            String userUuid, FavoriteTargetType targetType, String targetUuid);

    Page<Favorite> findAllByUserUuidAndTargetType(String userUuid, FavoriteTargetType targetType, Pageable pageable);

    @Modifying
    @Query("""
            delete from Favorite favorite
            where favorite.userUuid = :userUuid
                and favorite.targetType = :targetType
                and favorite.targetUuid = :targetUuid
            """)
    int deleteTarget(@Param("userUuid") String userUuid, @Param("targetType") FavoriteTargetType targetType,
                     @Param("targetUuid") String targetUuid);

    /** 회원 탈퇴 시 즐겨찾기를 모두 지운다 (MEM-45). */
    @Modifying
    @Query("delete from Favorite favorite where favorite.userUuid = :userUuid")
    int deleteAllOfUser(@Param("userUuid") String userUuid);
}
