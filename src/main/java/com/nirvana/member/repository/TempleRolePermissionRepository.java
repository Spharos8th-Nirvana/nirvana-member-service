package com.nirvana.member.repository;

import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.domain.TempleRolePermission;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TempleRolePermissionRepository extends JpaRepository<TempleRolePermission, Long> {
    Optional<TempleRolePermission> findByTempleUuidAndRole(String templeUuid, TempleRole role);

    boolean existsByTempleUuidAndRole(String templeUuid, TempleRole role);
}
