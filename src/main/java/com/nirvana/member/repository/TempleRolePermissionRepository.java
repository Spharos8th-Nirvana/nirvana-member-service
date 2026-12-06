package com.nirvana.member.repository;

import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.domain.TempleRolePermission;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TempleRolePermissionRepository extends JpaRepository<TempleRolePermission, Long> {
    Optional<TempleRolePermission> findByTempleUuidAndRole(String templeUuid, TempleRole role);

    boolean existsByTempleUuidAndRole(String templeUuid, TempleRole role);

    List<TempleRolePermission> findAllByTempleUuid(String templeUuid);

    /** 권한 수정용. 동시에 다른 항목을 바꿔도 한쪽 변경이 덮어쓰이지 않도록 행을 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from TempleRolePermission p where p.templeUuid = :templeUuid and p.role = :role")
    Optional<TempleRolePermission> lockByTempleUuidAndRole(@Param("templeUuid") String templeUuid,
                                                          @Param("role") TempleRole role);
}
