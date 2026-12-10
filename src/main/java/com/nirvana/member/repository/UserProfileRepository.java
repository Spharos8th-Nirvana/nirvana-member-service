package com.nirvana.member.repository;

import com.nirvana.member.domain.UserProfile;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
    boolean existsByUserUuid(String userUuid);

    Optional<UserProfile> findByUserUuidAndDeletedAtIsNull(String userUuid);

    List<UserProfile> findAllByUserUuidInAndDeletedAtIsNull(Collection<String> userUuids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select profile from UserProfile profile where profile.userUuid = ?1 and profile.deletedAt is null")
    Optional<UserProfile> lockActiveProfile(String userUuid);

    @Query(value = "select count(*) from userProfiles where nicknameActive = ?1", nativeQuery = true)
    long countActiveNickname(String nickname);

    /** 다른 회원이 쓰는 활성 닉네임 수. 대소문자만 바꾸는 등 자기 닉네임과 같게 비교되는 값은 세지 않는다. */
    @Query(value = "select count(*) from userProfiles where nicknameActive = ?1 and userUuid <> ?2",
            nativeQuery = true)
    long countActiveNicknameOfOthers(String nickname, String userUuid);
}
