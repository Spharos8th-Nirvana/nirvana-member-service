package com.nirvana.member.repository;

import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TempleMemberRepository extends JpaRepository<TempleMember, Long> {
    Optional<TempleMember> findByOperatorUuid(String operatorUuid);

    boolean existsByTempleUuidAndRole(String templeUuid, TempleRole role);

    Page<TempleMember> findAllByTempleUuidAndRoleNot(String templeUuid, TempleRole role, Pageable pageable);

    Optional<TempleMember> findByTempleUuidAndOperatorUuidAndRoleNot(
            String templeUuid, String operatorUuid, TempleRole role);
}
